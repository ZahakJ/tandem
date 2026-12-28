package io.github.zahakj.tandem.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
internal fun Modifier.deckFocus(focused: Boolean, color: Color = Palette.Accent): Modifier {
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

/**
 * The deck under the home on one screen, with half the height it has on a screen of its own: one line of a board at a
 * time, the strip of parts in place of the title, and every button on one line. The home over it shows the rest.
 */
private val LocalSlim = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun StudioDeck(modifier: Modifier = Modifier, slim: Boolean = false, side: Boolean = false) =
    androidx.compose.runtime.CompositionLocalProvider(LocalSlim provides slim, LocalSide provides side) { if (side) SideDeck(modifier) else if (slim) SlimDeck(modifier) else FullDeck(modifier) }

@Composable
private fun SlimDeck(modifier: Modifier) {
    Column(modifier.background(Palette.Night.copy(alpha = 1f)).swallowTaps().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val left = Studio.left.takeIf { !Studio.open }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!Studio.open) Studio.left = null } }
        if (Studio.leaving || left != null) { SlimLeave(left); return@Column }
        // An option held has the tabs' room too.
        if (Studio.level != Studio.Level.Adjust) DeckTabs()
        Box(Modifier.fillMaxWidth().weight(1f)) { DeckPage() }
        FitRow(Modifier.fillMaxWidth()) {
            if (Studio.dirty) Box(Modifier.size(9.dp).clip(CircleShape).background(Palette.Butter))
            HintButtons()
            if (!Studio.comparing) SaveButtons()
        }
    }
}

/** The leave question on one line of pictures: the home over it is the one after, so only what changed is told besides. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SlimLeave(left: Studio.Left?) {
    val lines = left?.lines ?: Studio.changes
    Text(Tx.s(R.string.studio_leave_title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LeavePictures(left, Modifier.weight(1.5f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(Tx.s(R.string.studio_unsaved, lines.size.coerceAtLeast(1)), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val told = if (lines.size > 4) lines.take(3) + Tx.s(R.string.studio_more, lines.size - 3) else lines
            told.forEach { ShrinkText(it, MaterialTheme.typography.labelLarge, maxLines = 1, color = Palette.Text) }
        }
    }
    LeaveAnswers(40.dp)
}

/** A line of buttons that is always whole: drawn a little smaller when it is longer than its room. */
@Composable
private fun FitRow(modifier: Modifier, content: @Composable () -> Unit) {
    val gap = 14.dp
    androidx.compose.ui.layout.Layout(content, modifier.clip(BarShape).background(Palette.Card.copy(alpha = 0.9f)).padding(horizontal = 12.dp, vertical = 5.dp)) { ms, c ->
        val all = ms.map { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = c.maxWidth * 4, maxHeight = c.maxHeight)) }
        val wide = all.sumOf { it.width } + gap.roundToPx() * (all.size - 1).coerceAtLeast(0)
        val high = all.maxOfOrNull { it.height } ?: 0
        val s = if (wide > c.maxWidth) c.maxWidth.toFloat() / wide else 1f
        layout(c.maxWidth, high) {
            var x = (c.maxWidth - wide * s) / 2f
            for (p in all) {
                p.placeRelativeWithLayer(x.toInt(), 0) {
                    scaleX = s; scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) 1f else 0f, 0.5f)
                    translationY = (high - p.height) / 2f
                }
                x += (p.width + gap.toPx()) * s
            }
        }
    }
}

@Composable
private fun FullDeck(modifier: Modifier) {
    // An opaque ground: the screen this covers must not show through the boards.
    Column(modifier.background(Palette.Night.copy(alpha = 1f)).swallowTaps().padding(horizontal = 16.dp, vertical = 12.dp)) {
        // Answered, the question stays as it was while the deck goes: the board never comes back for those frames.
        val left = Studio.left.takeIf { !Studio.open }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!Studio.open) Studio.left = null } }
        if (Studio.leaving || left != null) { LeaveDeck(left); return@Column }
        DeckFrame()
    }
}

/** The board or the cards of the tab on show. */
@Composable
private fun DeckPage() {
            when (Studio.tab) {
                Studio.Tab.Discover -> DiscoverDeck()
                Studio.Tab.Setups -> SetupsDeck()
                Studio.Tab.Parts -> {
                    val spot = StudioPlan.spot(Studio.spot)
                    val pointer = StudioPlan.pointer(Studio.spot, Studio.state())
                    BoardDeck(spot?.let { Tx.s(it.name) }.orEmpty(), spot?.glyph ?: Glyph.Grid, Tx.s(pointer ?: R.string.studio_parts_note), lit = Studio.level != Studio.Level.Spots)
                }
                Studio.Tab.Tune -> BoardDeck(Tx.s(R.string.tune_title), Glyph.Sliders, Tx.s(R.string.studio_tune_note), lit = true)
                Studio.Tab.Tools -> Studio.toolHeld?.let {
                    Column(Modifier.fillMaxSize().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val all = io.github.zahakj.tandem.data.ToolPlans.all
                        SegmentTrack(all.map(ToolText::name), all.indexOf(it), Palette.Lavender, Modifier.fillMaxWidth().border(2.dp, if (ToolChange.row < 0) Palette.Accent else Color.Transparent, RoundedCornerShape(14.dp)).testTag("studio-tools")) { i -> Studio.pickTool(all[i]) }
                        ToolChangePanel(it, Modifier.fillMaxWidth().weight(1f))
                    }
                }
                Studio.Tab.Share -> BoardDeck(Tx.s(R.string.studio_tab_share), Glyph.Share, Tx.s(R.string.studio_share_note), lit = true)
            }
}

/** The two buttons that are always the same: X saves, Y takes back. */
@Composable
private fun SaveButtons() {
        // The wheel is open: X and Y are not the Studio's until it closes.
        if (ColourPicker.open) return
        val dirty = Studio.dirty
        if (Studio.canUndo) ButtonHint("Y", Tx.s(if (Studio.undone) R.string.apps_sketch_redo else R.string.grid_undo), Palette.Butter, onClick = { Studio.undoLast() })
        ButtonHint("X", Tx.s(R.string.studio_hint_save), if (dirty) Palette.Mint else Palette.Muted, onClick = { Studio.save() })
}

/** Leaving with changes not saved: the home before and after, what changed, and the three answers. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun LeaveDeck(left: Studio.Left? = null) {
    val lines = left?.lines ?: Studio.changes
    // One block in the middle of the deck: the two pictures as wide as the deck has room, each right under its title;
    // what changed under them; the answers a step under that, the hints a step under those.
    // In a panel the block is narrow and as tall as the screen: the pictures take the height that is left, the
    // answers stand one under the other with their whole words.
    val side = LocalSide.current
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
        if (side) ShrinkText(Tx.s(R.string.studio_leave_title), MaterialTheme.typography.titleLarge, maxLines = 1, minScale = 0.7f, color = Palette.Text)
        else Text(Tx.s(R.string.studio_leave_title), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Spacer(Modifier.height(if (side) 6.dp else 12.dp))
        LeavePictures(left, if (side) Modifier.fillMaxWidth().weight(1f, fill = false) else Modifier.fillMaxWidth())
        Spacer(Modifier.height(if (side) 6.dp else 12.dp))
        Text(Tx.s(R.string.studio_unsaved, lines.size.coerceAtLeast(1)), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        // Two columns of what changed, three lines each at most.
        val room = if (side) 2 else 6
        val told = lines.take(if (lines.size > room) room - 1 else room)
        val more = if (lines.size > room) Tx.s(R.string.studio_more, lines.size - (room - 1)) else null
        val cells = told.map { it to Palette.Text } + listOfNotNull(more?.let { it to Palette.Muted })
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (text, ink) -> ShrinkText(text, MaterialTheme.typography.bodyMedium, Modifier.weight(1f), maxLines = 1, color = ink) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(if (side) 8.dp else 16.dp))
        LeaveAnswers(if (side) 36.dp else 52.dp)
        Spacer(Modifier.height(if (side) 8.dp else 16.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().testTag("side-hints").clip(RoundedCornerShape(if (side) 16.dp else 50.dp)).background(Palette.Card.copy(alpha = 0.9f)).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint, onClick = { Studio.leaveWith(Studio.leaveAt) })
            ButtonHint("B", Tx.s(R.string.studio_leave_stay), Palette.Lavender, onClick = { Studio.leaveWith(2) })
        }
    }
}

/** The home as it was saved and as it is now, side by side. */
@Composable
private fun LeavePictures(left: Studio.Left?, modifier: Modifier) {
    val slim = LocalSlim.current
    val was = if (left != null) left.was else Studio.savedLook
    val now = left?.now ?: Store.allSettings.look
    val before = if (left != null) left.before else Studio.beforeShot
    val after = if (left != null) left.after else Studio.afterShot
        // The pictures come once, as they will stay: no sketch stands in for the moment the home's picture takes.
        val seen = androidx.compose.animation.core.animateFloatAsState(if (left != null || Studio.shotTried) 1f else 0f, androidx.compose.animation.core.tween(if (Motion.still) 0 else 120), label = "leave-pictures")
        Row(modifier.graphicsLayer { alpha = seen.value }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The home as it was saved and as it is now: its own picture, taken the same way both times.
            @Composable
            fun Picture(title: String, look: io.github.zahakj.tandem.data.Look, shot: Studio.Shot?) {
                val spec = remember(look) { Themes.resolve(look) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                    Spacer(Modifier.height(if (slim) 3.dp else 6.dp))
                    val shape = if (shot != null) shot.image.width.toFloat() / shot.image.height.coerceAtLeast(1) else 16f / 9f
                    Box((if (slim) Modifier.weight(1f, fill = false).aspectRatio(shape, matchHeightConstraintsFirst = true) else Modifier.fillMaxWidth().aspectRatio(shape)).clip(PictureShape).background(spec.background)) {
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
}

/** The three answers, the highlighted one lit. */
@Composable
private fun LeaveAnswers(tall: Dp) {
    val answers = listOf(Triple(R.string.studio_hint_save, Palette.Mint, 0), Triple(R.string.studio_leave_discard, Palette.Peach, 1), Triple(R.string.studio_leave_stay, Palette.Lavender, 2))
    @Composable
    fun Answer(label: Int, color: Color, i: Int, modifier: Modifier) {
        val focused = Studio.leaveAt == i
        Box(
            modifier.height(tall).testTag("leave-answer").deckFocus(focused, color).clip(TileShape).background(if (focused) color.copy(alpha = 0.3f) else Palette.Card)
                .swallowTaps { Studio.leaveWith(i) }.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) { ShrinkText(Tx.s(label), MaterialTheme.typography.titleMedium, maxLines = 1, minScale = 0.6f, color = Palette.Text, textAlign = TextAlign.Center) }
    }
    // In a panel one under the other, each as wide as the panel: no answer loses a letter.
    if (LocalSide.current) Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { answers.forEach { (label, color, i) -> Answer(label, color, i, Modifier.fillMaxWidth()) } }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { answers.forEach { (label, color, i) -> Answer(label, color, i, Modifier.weight(1f)) } }
}

/** The tabs, the one on show lit, between L1 and R1. */
@Composable
private fun DeckTabs() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // All names in one size, the longest one's.
    val style = oneSize(Studio.Tab.entries.map { Tx.s(it.title) }, MaterialTheme.typography.labelMedium, tabRoom(maxWidth))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // L1 and R1 are the wheel's while it is open; the tabs keep their places.
        val turns = if (ColourPicker.open) Modifier.graphicsLayer { alpha = 0f } else Modifier
        Box(turns) { ButtonHint("L1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(-1) }) }
        Studio.Tab.entries.forEach { t ->
            val on = t == Studio.tab
            // The glyph over the name: five names side by side have a fifth of the screen each, and a name beside
            // its glyph was cut short (Discover, Fine-tune).
            if (LocalSlim.current) Box(
                Modifier.weight(1f).height(with(LocalDensity.current) { 20.sp.toDp() } + 8.dp).clip(ButtonShape).background(if (on) Palette.Accent else Palette.Card.copy(alpha = 0.7f))
                    .swallowTaps { Studio.goTab(t) }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(Tx.s(t.title), style = style, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1) }
            else Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Palette.Accent else Palette.Card.copy(alpha = 0.7f))
                    .swallowTaps { Studio.goTab(t) }.padding(horizontal = 4.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(16.dp)) { GlyphIcon(t.glyph, if (on) Palette.OnAccent else Palette.Muted) }
                Spacer(Modifier.height(2.dp))
                Text(Tx.s(t.title), style = style, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1)
            }
        }
        Box(turns) { ButtonHint("R1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(1) }) }
    }
}

/** A board of knobs under its title; the knob held opens over it as its strip of options. */
@Composable
private fun BoardDeck(title: String, glyph: Glyph, note: String, lit: Boolean) {
    val rows = Studio.rows()
    val held = if (Studio.level == Studio.Level.Adjust) Studio.row() else null
    val slim = LocalSlim.current
    // On a screen of its own the page is a stage: no title over it, the stage names what it shows.
    if (LocalSide.current && held == null) { SideBoard(rows, if (lit) Studio.knob else -1, title, glyph, note); return }
    val staged = !slim && (held == null || (held.en != DockPicker.ROW && held.en != BarPicker.ROW && held.en != RowPicker.ROW))
    Column(Modifier.fillMaxSize()) {
        if (staged) Unit else if (slim) {
            // Held, the strip has a title of its own. The parts are picked here: there is no room for them over the deck.
            if (held == null) { if (Studio.tab == Studio.Tab.Parts && !lit) SlimRail() else SlimTitle(title, glyph, rows) }
            // In a panel the home's rows stand under their name, like every other list there.
            else if (LocalSide.current && held.en == RowPicker.ROW) SideHead(RowPicker.heading() ?: held.label, held.icon, held.color)
        } else Row(Modifier.height(if (held == null) FocusPictureHeight else 72.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // The mark and the title on one centre line; the help under both, from the same edge.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(glyph, Palette.Accent, 32.dp, round = true)
                    Spacer(Modifier.width(10.dp))
                    ShrinkText((if (held?.en == RowPicker.ROW) RowPicker.heading() ?: held.label else null) ?: title, MaterialTheme.typography.titleLarge, Modifier.weight(1f), maxLines = 1, color = Palette.Text)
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
        if (!staged && (!slim || held == null)) Spacer(Modifier.height(if (slim) 4.dp else 8.dp))
        when {
            held != null && held.en == DockPicker.ROW -> if (LocalSide.current) SideDock(held) else HeldDock(held)
            held != null && held.en == BarPicker.ROW -> if (LocalSide.current) SideBar(held) else HeldBar(held)
            held != null && held.en == RowPicker.ROW -> HeldRows(io.github.zahakj.tandem.Libraries.all.orEmpty())
            held != null -> HeldKnob(held)
            rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(Tx.s(R.string.studio_part_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
            }
            staged -> StageBoard(rows, if (lit) Studio.knob else -1, title, glyph, note)
            else -> Board(rows, if (lit) Studio.knob else -1)
        }
    }
}

/** The strip of parts at the head of the slim deck; it runs on past the edge when it is longer than the screen. */
@Composable
private fun SlimRail() {
    val scroll = androidx.compose.foundation.rememberScrollState()
    val spots = Studio.spots()
    val at = spots.indexOfFirst { it.id == Studio.spot }
    LaunchedEffect(at, scroll.maxValue) { if (at >= 0 && spots.size > 1) scroll.animateScrollTo(scroll.maxValue * at / (spots.size - 1)) }
    // Parts that run on past an edge fade out there: a part is whole or plainly on its way out, never cut by the edge.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Box(
        Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val fade = 22.dp.toPx()
            val before = scroll.value > 0; val after = scroll.value < scroll.maxValue
            val left = if (rtl) after else before; val right = if (rtl) before else after
            if (left) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = fade), size = androidx.compose.ui.geometry.Size(fade, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            if (right) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width), topLeft = androidx.compose.ui.geometry.Offset(size.width - fade, 0f), size = androidx.compose.ui.geometry.Size(fade, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        },
        contentAlignment = Alignment.Center,
    ) { StudioRail(Modifier.horizontalScroll(scroll)) }
}

/** What the slim deck is on: the part or tab, and where on its board the highlight is. */
@Composable
private fun SlimTitle(title: String, glyph: Glyph, rows: List<SettingRow>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphChip(glyph, Palette.Accent, 24.dp, round = true)
        Spacer(Modifier.width(8.dp))
        ShrinkText(title, MaterialTheme.typography.titleMedium, Modifier.weight(1f), maxLines = 1, color = Palette.Text)
        val pages = (rows.size + StudioPlan.COLUMNS - 1) / StudioPlan.COLUMNS
        if (pages > 1) PageMarks(pages, Studio.knob / StudioPlan.COLUMNS) { rows.getOrNull(it * StudioPlan.COLUMNS)?.let { r -> Studio.focusKnob(r.en) } }
    }
}

/** One mark for each page of a board, the one on show longer. */
@Composable
private fun PageMarks(pages: Int, page: Int, modifier: Modifier = Modifier, go: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until pages) {
            val on = i == page
            Box(Modifier.size(if (on) 18.dp else 7.dp, 7.dp).clip(CircleShape).background(if (on) Palette.Accent else Palette.Muted.copy(alpha = 0.45f)).swallowTaps { go(i) })
        }
    }
}

@Composable
private fun Board(rows: List<SettingRow>, at: Int) {
    val slim = LocalSlim.current
    val shown = if (slim) 1 else BOARD_LINES
    // Two whole lines at a time, as tall as the deck has room for: no line is ever half in view. The highlight going
    // past the second line turns to the next two; the marks under the board say which pair is on show.
    val lines = rows.chunked(StudioPlan.COLUMNS)
    val pages = lines.chunked(shown)
    // Another part's board starts at its own first page.
    val turned = remember(Studio.tab, Studio.spot) { IntArray(1) }
    if (at >= 0) turned[0] = at / (StudioPlan.COLUMNS * shown)
    val page = turned[0].coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        val marks = if (pages.size > 1 && !slim) 18.dp else 0.dp
        val tall = if (slim) (maxHeight - 8.dp).coerceIn(72.dp, 150.dp) else ((maxHeight - marks - 8.dp - 10.dp * (BOARD_LINES - 1)) / BOARD_LINES).coerceIn(96.dp, 150.dp)
        Column(Modifier.fillMaxSize().padding(top = if (slim) 4.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pages.getOrNull(page).orEmpty().forEachIndexed { l, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEachIndexed { i, row -> KnobTile(row, focused = (page * shown + l) * StudioPlan.COLUMNS + i == at, tall = tall) }
                    repeat(StudioPlan.COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (pages.size > 1 && !slim) PageMarks(pages.size, page, Modifier.align(Alignment.BottomCenter).height(marks)) { i -> pages.getOrNull(i)?.firstOrNull()?.firstOrNull()?.let { Studio.focusKnob(it.en) } }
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
            .swallowTaps { Studio.tapKnob(row.en) }.padding(horizontal = 8.dp, vertical = if (LocalSlim.current) 6.dp else 8.dp),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(row.fillsPicture).clip(PictureShape).background(Palette.NightDeep.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            KnobPicture(row)
        }
        Spacer(Modifier.height(if (LocalSlim.current) 3.dp else 6.dp))
        // A long name takes a second line, a little smaller, before a letter of it is lost; the block keeps its
        // height either way, so every tile on a board has the same picture.
        // Its room grows with the text size the handheld is set to, and the picture gives way.
        Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { (if (LocalSlim.current) 17.sp else 30.sp).toDp() }), contentAlignment = Alignment.CenterStart) {
            ShrinkText(row.label, MaterialTheme.typography.labelLarge, maxLines = if (LocalSlim.current) 1 else 2, minScale = TileTextLeast, color = Palette.Text)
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

/** Where a number stands between its least and its most: one slim line of steps, those up to it lit. */
@Composable
private fun Scale(row: SettingRow, modifier: Modifier) {
    val steps = Dials.of[row.en]
    val n = (steps?.count ?: 12).coerceIn(2, 40)
    val at = steps?.at ?: Math.round((row.slider ?: 0f) * (n - 1))
    val color = row.color
    val dim = Palette.Muted.copy(alpha = 0.28f)
    Canvas(modifier.mirroredInRtl().testTag("dial-scale")) {
        val gap = size.width / n * 0.22f
        val w = size.width / n - gap
        for (i in 0 until n) drawRoundRect(if (i <= at) color else dim, Offset(i * (w + gap) + gap / 2, 0f), Size(w, size.height), CornerRadius(size.height / 2))
    }
}

/** The knob held: its options as a strip of pictures (or a dial's ladder), the one the D-pad is on lit. */
@Composable
private fun HeldKnob(row: SettingRow) {
    val options = row.options
    if (LocalSide.current && (options == null || Studio.sideGrid(row))) { if (options != null) SideKnob(row) else SideDial(row); return }
    if (!LocalSlim.current) { if (options != null) StageKnob(row) else StageDial(row); return }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            row.icon?.let { GlyphChip(it, row.color, if (LocalSlim.current) 22.dp else 30.dp); Spacer(Modifier.width(8.dp)) }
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
        // R2 adjusts a wallpaper that is a picture; the deck's own hints say so.
        val adjusts = remember(row, Studio.option) { options.getOrNull(Studio.option)?.first?.let { row.adjust?.invoke(it) } }
        ArtFraming.Offer(adjusts?.file, hint = false) { adjusts?.open?.invoke() }
        LazyRow(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, horizontal = true, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (LocalSlim.current) 5.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val beat = androidx.compose.runtime.produceState(0, owner) { owner.everyWhileShown({ 2_600L }) { value++ } }
    androidx.compose.runtime.key(beat.value) { content() }
}

@Composable
private fun OptionCard(label: String, detail: String?, focused: Boolean, inUse: Boolean, color: Color, bleed: Boolean, onTap: () -> Unit, picture: @Composable () -> Unit) {
    Column(
        Modifier.width(if (LocalSlim.current) 150.dp else 196.dp).fillMaxHeight().testTag(PictureFit.TILE).deckFocus(focused).clip(TileShape).background(Palette.Card.copy(alpha = if (focused) 1f else 0.82f))
            .swallowTaps(onTap).padding(horizontal = 8.dp, vertical = if (LocalSlim.current) 6.dp else 8.dp),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(bleed).clip(PictureShape).background(Palette.NightDeep.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            picture()
        }
        Spacer(Modifier.height(if (LocalSlim.current) 3.dp else 6.dp))
        // The mark of what is on stands beside the name: over the picture it covered a part of it.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ShrinkText(label, MaterialTheme.typography.titleSmall, maxLines = if (LocalSlim.current) 1 else 2, minScale = TileTextLeast, color = Palette.Text) }
            if (inUse) { Spacer(Modifier.width(6.dp)); InUseDot(color) }
        }
        if (detail != null && !LocalSlim.current) ShrinkText(detail, MaterialTheme.typography.labelSmall, maxLines = 2, minScale = TileTextLeast, color = Palette.Muted)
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
    val slim = LocalSlim.current
    if (LocalSide.current) { SideDiscover(rails); return }
    if (!slim) { StageDiscover(rails); return }
    Column(Modifier.fillMaxSize()) {
        // Slim: one rail at a time, as tall as the deck has room for.
        LazyColumn(Modifier.fillMaxWidth().weight(1f).then(if (slim) Modifier else Modifier.fadingEdges(state, dpad = false)), state = state, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(rails, key = { _, r -> r.id }) { ri, r ->
                Column(if (slim) Modifier.fillParentMaxHeight() else Modifier) {
                    Text(r.title, Modifier.padding(start = 8.dp, top = if (slim) 0.dp else 4.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                    val row = rememberLazyListState()
                    CardInView(row, r.id)
                    LazyRow(
                        (if (slim) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth()).fadingEdges(row, horizontal = true, dpad = false), state = row,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (slim) 5.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(r.cards, key = { _, c -> c.key }) { ci, c ->
                            val focused by remember(r.id, ri, ci) { androidx.compose.runtime.derivedStateOf { Studio.rail == ri && (Studio.cardAt[r.id] ?: 0) == ci } }
                            LookCard(c, ri, ci, focused = focused, tried = Studio.trying == c.key)
                        }
                    }
                }
            }
        }
        if (!slim) CardDetail()
    }
}

@Composable
private fun RailInView(state: androidx.compose.foundation.lazy.LazyListState) {
    KeepInView(state, Studio.rail, room = if (LocalSlim.current) 0.dp else KeepRoom)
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
    Column((if (LocalSlim.current) Modifier.width(158.dp).fillMaxHeight() else Modifier.width(184.dp).height(142.dp)).testTag(PictureFit.TILE).deckFocus(focused, accent).clip(TileShape).background(spec?.card ?: Palette.Card).swallowTaps { Studio.tapCard(rail, at) }) {
        // The miniature is of the look the card gives: the home it would put on.
        val gives = remember(c, now) { c.change?.invoke(now) }
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(bleed = spec != null && gives != null), contentAlignment = Alignment.Center) {
            // Only the look that is on the home moves: a miniature set going as the highlight passes costs a frame.
            // In a layer of its own: the ring fading in over the card draws the card again, not this picture.
            if (spec != null && gives != null) ThemeMiniature(gives, Modifier.fillMaxSize().graphicsLayer(), moving = tried, spec = spec)
            else FitGlyph(c.glyph, Palette.Accent)
            if (tried) Text(
                Tx.s(R.string.studio_trying), Modifier.align(Alignment.TopStart).padding(6.dp).darkChip(MarkShape).padding(horizontal = 8.dp, vertical = 2.dp),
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
    if (LocalSide.current) { SideSetups(); return }
    if (!LocalSlim.current) { StageSetups(); return }
    val cards = StudioLooks.setups()
    val at = Studio.setupAt.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val state = rememberLazyListState()
    val lines = cards.chunked(StudioPlan.COLUMNS)
    val slim = LocalSlim.current
    KeepInView(state, at / StudioPlan.COLUMNS, room = if (slim) 0.dp else KeepRoom)
    Column(Modifier.fillMaxSize()) {
        if (!slim) ShrinkText(Tx.s(R.string.studio_setup_replaces), MaterialTheme.typography.bodySmall, Modifier.padding(horizontal = 8.dp), maxLines = 2, color = Palette.Muted)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).then(if (slim) Modifier else Modifier.fadingEdges(state, dpad = false)), state = state,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = if (slim) 4.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(lines, key = { _, line -> line.first().key }) { l, line ->
                Row(if (slim) Modifier.fillParentMaxHeight() else Modifier.height(142.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEachIndexed { i, c -> SetupTile(c, focused = l * StudioPlan.COLUMNS + i == at) { Studio.tapSetup(l * StudioPlan.COLUMNS + i) } }
                    repeat(StudioPlan.COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (!slim) ShrinkText(cards.getOrNull(at)?.detail.orEmpty(), MaterialTheme.typography.bodySmall, Modifier.padding(horizontal = 8.dp).height(34.dp), maxLines = 2, minScale = TileTextLeast, color = Palette.Muted)
    }
}

/** A whole home as a tile: a sketch of its layout in its own theme, its name, and a dot while it is the one on. */
@Composable
private fun RowScope.SetupTile(c: StudioLooks.SetupCard, focused: Boolean, onTap: () -> Unit) {
    val spec = remember(c.key, c.look, c.theme) { c.look?.let { Themes.resolve(it) } ?: c.theme }
    Column(Modifier.weight(1f).fillMaxHeight().testTag(PictureFit.TILE).deckFocus(focused, c.color).clip(TileShape).background(spec?.card ?: Palette.Card).swallowTaps(onTap)) {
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


@Composable
private fun HintButtons() {
        if (ColourPicker.open) { ColourHints(); return }
        if (Studio.comparing) {
            Text(Tx.s(R.string.studio_compare_before), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Butter, maxLines = 1)
            ButtonHint("A", Tx.s(R.string.studio_compare_back), Palette.Mint, onClick = { Studio.tapCompare() })
            return
        }
        if (Studio.holdsRows) { RowHints(); return }
        val a: String
        val b: String
        // Read through a derived state: the hints change when the answer does, not on every move.
        val wears by remember { androidx.compose.runtime.derivedStateOf { Studio.focusedCard()?.change != null } }
        when {
            Studio.tab == Studio.Tab.Discover -> {
                a = Tx.s(if (wears) R.string.studio_hint_wear else R.string.settings_a_open)
                b = Tx.s(if (Studio.trying != null) R.string.studio_hint_take_off else R.string.common_close)
            }
            Studio.tab == Studio.Tab.Tools -> { a = Tx.s(R.string.common_choose); b = Tx.s(R.string.common_close) }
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
        if (Studio.level == Studio.Level.Adjust && ArtFraming.offered != null) ButtonHint("R2", Tx.s(R.string.frame_adjust), Palette.Sky, onClick = { ArtFraming.offered?.invoke() })
        // Nothing to choose, nothing to press.
        if (Studio.level == Studio.Level.Adjust || Studio.row()?.fixed != true) ButtonHint("A", a, Palette.Mint, onClick = { Studio.tapA() })
        ButtonHint("Select", Tx.s(R.string.studio_compare_before), Palette.Butter, onClick = { Studio.tapCompare() })
        ButtonHint("B", b, Palette.Lavender, onClick = { Studio.tapB() })
}

/** Bar icons, held: the system bar's buttons in its order, the ones put away faint ([BarPicker]). */
@Composable
private fun HeldBar(row: SettingRow) {
    val all = BarPicker.list()
    val at = all.indexOf(BarPicker.at).coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            row.icon?.let { GlyphChip(it, row.color, if (LocalSlim.current) 22.dp else 30.dp); Spacer(Modifier.width(8.dp)) }
            Text(row.label, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            Text(row.value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.textOn(row.color, Palette.NightDeep), maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        val state = rememberLazyListState()
        KeepInView(state, at, room = 60.dp)
        LazyRow(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, horizontal = true, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (LocalSlim.current) 5.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(all, key = { _, id -> id }) { i, id ->
                val on = BarPicker.shown(id)
                val ink by animateFloatAsState(if (on) 1f else 0.35f, Motion.fade(160), label = "bar-icon")
                OptionCard(
                    SystemBar.item(id)?.title.orEmpty(), if (BarPicker.docked(id)) Tx.s(R.string.studio_part_dock) else null, focused = i == at, inUse = on, color = row.color, bleed = false,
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
            row.icon?.let { GlyphChip(it, row.color, if (LocalSlim.current) 22.dp else 30.dp); Spacer(Modifier.width(8.dp)) }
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
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (LocalSlim.current) 5.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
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

// --- The stage: the choice under the highlight as large as the page, the others whole under it -----------------------

/** A picture that stands on a ground of its own (the wallpaper): it paints none, and grows to the room it has. */
internal val LocalStage = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A picture in the strip under the stage: small, so it shows one or two things large instead of many tiny. */
internal val LocalThumb = androidx.compose.runtime.staticCompositionLocalOf { false }

private val StageShape = RoundedCornerShape(22.dp)

/** One thing to choose: its name, a line about it, and its picture, small ([large] false) or as large as there is room. */
private class Pick(
    val key: String, val name: String, val detail: String?, val inUse: Boolean, val accent: Color,
    val band: Color? = null, val ink: Color? = null, val soft: Color? = null,
    val ground: (@Composable () -> Unit)? = null,
    val picture: @Composable (large: Boolean) -> Unit,
)

/** The tabs on one line, the page, and one bar for what is unsaved, the buttons and Save. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DeckFrame() {
    // An option held has the tabs' room too.
    if (Studio.level != Studio.Level.Adjust) { TabLine(); Spacer(Modifier.height(10.dp)) }
    Box(Modifier.fillMaxWidth().weight(1f)) { DeckPage() }
    Spacer(Modifier.height(10.dp))
    FitRow(Modifier.fillMaxWidth()) {
        val dirty = Studio.dirty
        if (dirty) Box(Modifier.size(10.dp).clip(CircleShape).background(Palette.Butter))
        if (dirty) Text(Tx.s(R.string.studio_unsaved, Studio.changes.size.coerceAtLeast(1)), style = MaterialTheme.typography.labelLarge, color = Palette.textOn(Palette.Butter), maxLines = 1)
        HintButtons()
        if (!Studio.comparing) SaveButtons()
    }
}

/** What a tab's name has of [wide], the line with L1 and R1 at its ends. */
private fun tabRoom(wide: Dp): Dp = ((wide - 76.dp - 6.dp * (Studio.Tab.entries.size + 1)) / Studio.Tab.entries.size - 12.dp).coerceAtLeast(1.dp)

@Composable
private fun TabLine() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val style = oneSize(Studio.Tab.entries.map { Tx.s(it.title) }, MaterialTheme.typography.titleSmall, tabRoom(maxWidth))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // L1 and R1 are the wheel's while it is open; the tabs keep their places.
        val turns = if (ColourPicker.open) Modifier.graphicsLayer { alpha = 0f } else Modifier
        Box(turns) { ButtonHint("L1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(-1) }) }
        Studio.Tab.entries.forEach { t ->
            val on = t == Studio.tab
            Box(
                Modifier.weight(1f).height(34.dp).clip(ButtonShape).background(if (on) Palette.Accent else Color.Transparent).swallowTaps { Studio.goTab(t) }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(Tx.s(t.title), style = style, color = if (on) Palette.OnAccent else Palette.Muted, maxLines = 1) }
        }
        Box(turns) { ButtonHint("R1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(1) }) }
    }
}

/** The wallpaper of this screen, a little dimmed: what every picture stands on unless it brings its own. */
@Composable
private fun OwnGround() {
    WallpaperArt(Store.settings.look.wallBottom, ScreenSlot.Bottom, false)
    Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 0.28f)))
}

@Composable
private fun Badge(text: String, modifier: Modifier) {
    Text(text, modifier.padding(10.dp).darkChip(MarkShape).padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge, color = Palette.OnChip, maxLines = 1)
}

/** The stage of a list of choices and the strip of all of them under it. */
@Composable
private fun StagePicks(picks: List<Pick>, at: Int, badge: String? = null, onTap: (Int) -> Unit, head: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        head()
        Spacer(Modifier.height(8.dp))
        val p = picks.getOrNull(at)
        Box(Modifier.fillMaxWidth().weight(1f).testTag("deck-stage").clip(StageShape).background(Palette.NightDeep).swallowTaps { onTap(at) }) {
            if (p != null) {
                val ground = p.ground
                if (ground != null) ground() else OwnGround()
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalStage provides true) { androidx.compose.runtime.key(p.key) { p.picture(true) } }
                    }
                    Row(Modifier.fillMaxWidth().background(p.band ?: Palette.Night.copy(alpha = 0.72f)).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            ShrinkText(p.name, MaterialTheme.typography.headlineSmall, maxLines = 1, minScale = 0.7f, color = p.ink ?: Palette.Text)
                            if (!p.detail.isNullOrBlank()) ShrinkText(p.detail, MaterialTheme.typography.bodyLarge, maxLines = 2, minScale = 0.8f, color = p.soft ?: Palette.Muted)
                        }
                        if (p.inUse) { Spacer(Modifier.width(10.dp)); InUseDot(p.accent, size = 16.dp) }
                    }
                }
                if (badge != null) Badge(badge, Modifier.align(Alignment.TopStart))
            }
        }
        Spacer(Modifier.height(10.dp))
        Strip(picks.size, at, { picks[it].key }, tall = 88.dp) { i, wide ->
            val k = picks[i]
            val on = i == at
            Column(
                Modifier.width(wide).fillMaxHeight().testTag("deck-thumb").deckFocus(on, k.accent).clip(TileShape).background(if (on) Palette.Accent.copy(alpha = 0.24f) else Palette.Card.copy(alpha = 0.8f)).swallowTaps { onTap(i) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(PictureShape), contentAlignment = Alignment.Center) {
                    k.ground?.invoke()
                    androidx.compose.runtime.CompositionLocalProvider(LocalStage provides true, LocalThumb provides true) { k.picture(false) }
                }
                Spacer(Modifier.height(3.dp))
                // The one in use says so beside its name, off the picture.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f, fill = false)) { ShrinkText(k.name, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.7f, color = if (on) Palette.Text else Palette.Muted) }
                    if (k.inUse) InUseDot(k.accent, size = 9.dp)
                }
            }
        }
    }
}

/**
 * A line of [n] things of which five show, each whole: it moves by whole things, the one at [at] kept in the middle
 * where the ends allow, so nothing is ever cut at an edge. Fewer than five stand in the middle.
 */
@Composable
private fun Strip(n: Int, at: Int, key: (Int) -> Any, tall: Dp, item: @Composable (index: Int, wide: Dp) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(tall)) {
        val shown = 5
        val gap = 10.dp
        val edge = 4.dp
        val wide = (maxWidth - edge * 2 - gap * (shown - 1)) / shown
        val first = (at - shown / 2).coerceIn(0, (n - shown).coerceAtLeast(0))
        val state = rememberLazyListState(first)
        LaunchedEffect(first) { state.animateScrollToItem(first) }
        LazyRow(
            Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(horizontal = edge, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        ) {
            items(n, key = key) { i -> item(i, wide) }
        }
    }
}

/** The option held, by name, and the part it belongs to. */
@Composable
private fun Crumb(row: SettingRow) {
    val part = when (Studio.tab) {
        Studio.Tab.Parts -> StudioPlan.spot(Studio.spot)?.let { Tx.s(it.name) }
        Studio.Tab.Tune -> Tx.s(R.string.tune_title)
        else -> Tx.s(Studio.tab.title)
    }
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        row.icon?.let { GlyphChip(it, row.color, 32.dp, round = true); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f)) { ShrinkText((if (row.en == RowPicker.ROW) RowPicker.heading() else null) ?: row.label, MaterialTheme.typography.titleLarge, maxLines = 1, minScale = 0.7f, color = Palette.Text) }
        if (part != null) { Spacer(Modifier.width(10.dp)); Text(part, style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1) }
    }
}

/** A knob held: its options on the stage. */
@Composable
private fun StageKnob(row: SettingRow) {
    val options = row.options ?: return
    val look = row.optionLook
    val art = row.optionArt
    val extra = row.pickerExtra
    val replays = row.en in StudioPlan.motion
    // R2 adjusts a wallpaper that is a picture; the deck's own hints say so.
    val adjusts = remember(row, Studio.option) { options.getOrNull(Studio.option)?.first?.let { row.adjust?.invoke(it) } }
    ArtFraming.Offer(adjusts?.file, hint = false) { adjusts?.open?.invoke() }
    val picks = options.map { (id, label) ->
        Pick(id, label, row.optionDetails?.get(id), id == row.selected, row.color) { large ->
            when {
                look != null -> if (replays && large) Replaying { look(id) } else look(id)
                art != null -> FitPicture(most = if (large) 7f else 2.2f) { art(id, Palette.Text) }
                else -> ShrinkText(label, if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.labelLarge, Modifier.padding(8.dp), maxLines = 2, minScale = 0.5f, color = Palette.Text)
            }
        }
    } + listOfNotNull(extra?.let { e -> Pick("#extra", e.first, null, false, row.color) { FitGlyph(Glyph.Plus, row.color) } })
    StagePicks(picks, Studio.option, onTap = { Studio.tapOption(it) }) { Crumb(row) }
}

/** A dial held: its ladder on the stage, the arrows at its sides. */
@Composable
private fun StageDial(row: SettingRow) {
    Column(Modifier.fillMaxSize()) {
        Crumb(row)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(StageShape).background(Palette.NightDeep)) {
            OwnGround()
            Column(Modifier.fillMaxSize()) {
                // Mirrored with the row in right to left: each arrow points out, away from the dial.
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                val picture = row.preview
                // The thing itself at the value it has, large; where it is on its scale, slim, under it. A number with
                // nothing to look at (a volume) has the scale alone.
                if (picture != null) Box(Modifier.fillMaxWidth().weight(1f).padding(start = 14.dp, end = 14.dp, top = 12.dp).testTag("dial-picture"), contentAlignment = Alignment.Center) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalStage provides true) { picture() }
                }
                Row(
                    (if (picture != null) Modifier.fillMaxWidth().height(52.dp) else Modifier.fillMaxWidth().weight(1f)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ButtonHint(if (rtl) "▶" else "◀", "", row.color, onClick = { Studio.tapDial(-1) })
                    if (picture != null) Scale(row, Modifier.weight(1f).height(10.dp)) else Ladder(row, Modifier.weight(1f).fillMaxHeight(0.62f))
                    ButtonHint(if (rtl) "◀" else "▶", "", row.color, onClick = { Studio.tapDial(1) })
                }
                Row(Modifier.fillMaxWidth().background(Palette.Night.copy(alpha = 0.72f)).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        ShrinkText(row.value, MaterialTheme.typography.headlineSmall, maxLines = 1, minScale = 0.7f, color = Palette.Text)
                        helpOf(row)?.let { ShrinkText(it, MaterialTheme.typography.bodyLarge, maxLines = 2, minScale = 0.8f, color = Palette.Muted) }
                    }
                }
            }
        }
    }
}

/** A row's help as the Studio says it: where the Studio's buttons do other things it has its own. */
@Composable
private fun helpOf(r: SettingRow): String? =
    (StudioPlan.where(r.en, Store.settings.look.homeLayout) ?: StudioPlan.help[r.en])?.let { Tx.s(it) } ?: r.help?.takeIf { it.isNotBlank() }

/**
 * A board: the knob under the highlight on the stage (what it is set to now, large, with its name, its value and
 * what it does), and the board's knobs under it, two whole lines at a time.
 */
@Composable
private fun StageBoard(rows: List<SettingRow>, at: Int, title: String, glyph: Glyph, note: String) {
    val row = rows.getOrNull(at)
    // Nothing under the highlight yet (the part is still being chosen on the home): the board's first knob stands for it.
    val shown = row ?: rows.firstOrNull()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).testTag("deck-stage").clip(StageShape).background(Palette.NightDeep)) {
            OwnGround()
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight().background(Palette.Night.copy(alpha = 0.62f)).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
                    if (row != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlyphChip(glyph, Palette.Accent, 26.dp, round = true)
                            Spacer(Modifier.width(8.dp))
                            ShrinkText(title, MaterialTheme.typography.titleSmall, maxLines = 1, minScale = 0.7f, color = Palette.Muted)
                        }
                        Spacer(Modifier.height(8.dp))
                        ShrinkText(row.label, MaterialTheme.typography.headlineSmall, maxLines = 2, minScale = 0.7f, color = Palette.Text)
                        val value = row.shownValue.ifEmpty { row.aLabel }
                        if (value.isNotBlank()) ShrinkText(value, MaterialTheme.typography.titleMedium, maxLines = 1, minScale = 0.7f, color = Palette.textOn(row.color, Palette.NightDeep))
                        Spacer(Modifier.height(6.dp))
                        ShrinkText(helpOf(row) ?: note, MaterialTheme.typography.bodyMedium, maxLines = 3, minScale = 0.8f, color = Palette.Muted)
                    } else {
                        ShrinkText(title, MaterialTheme.typography.headlineSmall, maxLines = 2, minScale = 0.7f, color = Palette.Text)
                        Spacer(Modifier.height(6.dp))
                        ShrinkText(note, MaterialTheme.typography.bodyLarge, maxLines = 3, minScale = 0.8f, color = Palette.Muted)
                    }
                }
                if (shown != null && shown.en !in StudioPlan.heard) Box(Modifier.weight(1.1f).fillMaxHeight().padding(12.dp).clip(PictureShape), contentAlignment = Alignment.Center) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalStage provides true) { androidx.compose.runtime.key(shown.en) { KnobPicture(shown) } }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Tall enough for a name on two lines over its value, clear of the ring.
        Lines(rows.size, at, tall = 70.dp, key = Studio.tab to Studio.spot, go = { i -> rows.getOrNull(i)?.let { Studio.focusKnob(it.en) } }) { i ->
            val r = rows[i]
            val on = i == at
            Row(
                Modifier.weight(1f).fillMaxHeight().testTag("deck-knob").deckFocus(on).clip(TileShape).background(if (on) Palette.Accent.copy(alpha = 0.24f) else Palette.Card.copy(alpha = 0.8f))
                    .swallowTaps { Studio.tapKnob(r.en) }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                r.icon?.let { GlyphChip(it, r.color, 30.dp, round = true); Spacer(Modifier.width(8.dp)) }
                Column(Modifier.weight(1f)) {
                    // A long name takes a second line before it loses a letter.
                    ShrinkText(r.label, MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp), maxLines = 2, minScale = 0.8f, color = Palette.Text)
                    ShrinkText(r.shownValue.ifEmpty { r.aLabel }, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.7f, color = Palette.Muted)
                }
            }
        }
    }
}

/**
 * [n] things three to a line, two whole lines at a time: the highlight going past the second line turns to the next
 * two, and the marks under them say which pair is on show.
 */
@Composable
private fun Lines(n: Int, at: Int, tall: Dp, key: Any?, go: (Int) -> Unit, item: @Composable RowScope.(Int) -> Unit) {
    val per = StudioPlan.COLUMNS * 2
    val pages = (n + per - 1) / per
    val turned = remember(key) { IntArray(1) }
    if (at >= 0) turned[0] = at / per
    val page = turned[0].coerceIn(0, (pages - 1).coerceAtLeast(0))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in 0 until 2) {
            Row(Modifier.fillMaxWidth().height(tall).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in 0 until StudioPlan.COLUMNS) {
                    val i = page * per + l * StudioPlan.COLUMNS + c
                    if (i < n) item(i) else Spacer(Modifier.weight(1f))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.Center) {
            if (pages > 1) PageMarks(pages, page) { p -> go(p * per) }
        }
    }
}

/** Setups: the one under the highlight on the stage, as the home it gives, and all of them under it. */
@Composable
private fun StageSetups() {
    val cards = StudioLooks.setups()
    val at = Studio.setupAt.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val c = cards.getOrNull(at)
    @Composable
    fun Sketch(k: StudioLooks.SetupCard, m: Modifier) {
        val spec = remember(k.key, k.look, k.theme) { k.look?.let { Themes.resolve(it) } ?: k.theme }
        Box(m, contentAlignment = Alignment.Center) {
            if (k.look != null) LayoutPreview(k.layout, Modifier.fillMaxSize(), rounded = false, look = k.look, theme = spec)
            else LayoutPreview(k.layout, Modifier.fillMaxSize(), rounded = false, sketch = k.sketch, theme = k.theme)
            k.glyph?.let { g -> Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { FitGlyph(g, k.color) } }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).testTag("deck-stage").clip(StageShape).background(Palette.NightDeep)) {
            if (c != null) Row(Modifier.fillMaxSize()) {
                androidx.compose.runtime.key(c.key) { Sketch(c, Modifier.weight(1.25f).fillMaxHeight()) }
                Column(Modifier.weight(1f).fillMaxHeight().background(Palette.Card).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { ShrinkText(c.name, MaterialTheme.typography.headlineSmall, maxLines = 2, minScale = 0.7f, color = Palette.Text) }
                        if (c.inUse()) { Spacer(Modifier.width(8.dp)); InUseDot(c.color, size = 16.dp) }
                    }
                    ShrinkText(c.kind, MaterialTheme.typography.titleSmall, maxLines = 1, minScale = 0.7f, color = Palette.textOn(c.color, Palette.Card))
                    if (c.detail.isNotBlank()) { Spacer(Modifier.height(6.dp)); ShrinkText(c.detail, MaterialTheme.typography.bodyMedium, maxLines = 3, minScale = 0.8f, color = Palette.Muted) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Lines(cards.size, at, tall = 72.dp, key = Unit, go = { i -> Studio.tapSetup(i.coerceIn(0, (cards.size - 1).coerceAtLeast(0))) }) { i ->
            val k = cards[i]
            val on = i == at
            Column(
                Modifier.weight(1f).fillMaxHeight().testTag("deck-knob").deckFocus(on, k.color).clip(TileShape).background(if (on) Palette.Accent.copy(alpha = 0.24f) else Palette.Card.copy(alpha = 0.8f)).swallowTaps { Studio.tapSetup(i) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Sketch(k, Modifier.fillMaxWidth().weight(1f).clip(PictureShape))
                Spacer(Modifier.height(2.dp))
                ShrinkText(k.name, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.7f, color = if (on) Palette.Text else Palette.Muted)
            }
        }
    }
}

/** Discover: the rails by name on one line, none cut, and the cards of the one the D-pad is on. */
@Composable
private fun StageDiscover(rails: List<StudioLooks.Rail>) {
    val ri = Studio.rail.coerceIn(0, (rails.size - 1).coerceAtLeast(0))
    val r = rails.getOrNull(ri) ?: return
    val at = (Studio.cardAt[r.id] ?: 0).coerceIn(0, (r.cards.size - 1).coerceAtLeast(0))
    val now = Store.allSettings.look
    val picks = remember(r, now) {
        r.cards.map { c ->
            val spec = c.specFor(now)
            val gives = c.change?.invoke(now)
            val ground: (@Composable () -> Unit)? = if (spec != null) ({ Box(Modifier.fillMaxSize().background(spec.backgroundDeep)) }) else null
            Pick(
                c.key, c.name, c.detail.substringBefore('\n').ifBlank { c.sub }, c.inUse(now), spec?.accent ?: Palette.Accent,
                band = spec?.card, ink = spec?.text, soft = spec?.muted, ground = ground,
            ) { large ->
                // A theme with a painted wallpaper: on the stage the icons stand low and small, the painting is what
                // the card is about. On a drawn wallpaper they are the picture, large in the middle.
                val painted = spec?.wallpaperTop != null && gives?.wallTop == "theme"
                if (spec != null && gives != null) ThemeMiniature(gives, Modifier.fillMaxSize().graphicsLayer(), moving = large && Studio.trying == c.key, tile = if (!large) 20.dp else if (painted) 54.dp else 92.dp, spec = spec, low = large && painted)
                else FitGlyph(c.glyph, Palette.Accent)
            }
        }
    }
    StagePicks(picks, at, badge = if (Studio.trying == r.cards.getOrNull(at)?.key) Tx.s(R.string.studio_trying) else null, onTap = { Studio.tapCard(ri, it) }) {
        Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            rails.forEachIndexed { i, rail ->
                val on = i == ri
                Box(
                    Modifier.weight(1f).fillMaxHeight().testTag("deck-rail").clip(RoundedCornerShape(18.dp)).background(if (on) Palette.Card else Color.Transparent).swallowTaps { Studio.tapCard(i, Studio.cardAt[rail.id] ?: 0) }.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { ShrinkText(rail.title, MaterialTheme.typography.titleSmall.copy(lineHeight = 17.sp), maxLines = 2, minScale = 0.8f, color = if (on) Palette.Text else Palette.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

// --- The panel: on one wide screen the options stand beside the home, which shows every change itself -----------------

/** The deck is a panel beside the home: narrow and as tall as the screen, its choices in lines that run down. */
internal val LocalSide = androidx.compose.runtime.staticCompositionLocalOf { false }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SideDeck(modifier: Modifier) {
    Column(modifier.background(Palette.Night.copy(alpha = 1f)).swallowTaps().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val left = Studio.left.takeIf { !Studio.open }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!Studio.open) Studio.left = null } }
        if (Studio.leaving || left != null) { LeaveDeck(left); return@Column }
        // An option held has the tabs' room too.
        if (Studio.level != Studio.Level.Adjust) SideTabs()
        Box(Modifier.fillMaxWidth().weight(1f)) { DeckPage() }
        // The buttons at the foot, on as many lines as they need: never drawn small to fit one.
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().testTag("side-hints").clip(RoundedCornerShape(16.dp)).background(Palette.Card.copy(alpha = 0.9f)).padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            HintButtons()
            if (!Studio.comparing) SaveButtons()
        }
    }
}

/** The tabs on one slim line: each its mark, the one shown with its name. */
@Composable
private fun SideTabs() {
    Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        val turns = if (ColourPicker.open) Modifier.graphicsLayer { alpha = 0f } else Modifier
        Box(turns) { ButtonHint("L1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(-1) }) }
        Studio.Tab.entries.forEach { t ->
            val on = t == Studio.tab
            Row(
                (if (on) Modifier.weight(1f) else Modifier.width(24.dp)).fillMaxHeight().testTag("side-tab").clip(ButtonShape).background(if (on) Palette.Accent else Palette.Card.copy(alpha = 0.7f))
                    .swallowTaps { Studio.goTab(t) }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                // The one shown is its name, whole; the others their marks.
                if (on) ShrinkText(Tx.s(t.title), MaterialTheme.typography.labelLarge, maxLines = 1, minScale = 0.6f, color = Palette.OnAccent)
                else Box(Modifier.size(15.dp)) { GlyphIcon(t.glyph, Palette.Muted) }
            }
        }
        Box(turns) { ButtonHint("R1", "", Palette.Lavender, onClick = { if (!ColourPicker.open) Studio.stepTab(1) }) }
    }
}

/** A line over a list: what it is a list of. */
@Composable
private fun SideHead(title: String, glyph: Glyph? = null, color: Color = Palette.Accent, part: String? = null) {
    Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (glyph != null) { GlyphChip(glyph, color, 24.dp, round = true); Spacer(Modifier.width(8.dp)) }
        Box(Modifier.weight(1f)) { ShrinkText(title, MaterialTheme.typography.titleMedium, maxLines = 1, minScale = 0.7f, color = Palette.Text) }
        if (part != null) { Spacer(Modifier.width(8.dp)); ShrinkText(part, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.7f, color = Palette.Muted) }
    }
}

/** What the thing under the highlight is, in up to three lines at the foot of the list, as tall as the text size makes them; its room is kept when there is nothing to say. */
@Composable
internal fun SideAbout(text: String?) {
    Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { 40.sp.toDp() }).padding(horizontal = 6.dp).testTag("side-about"), contentAlignment = Alignment.CenterStart) {
        if (!text.isNullOrBlank()) ShrinkText(text, MaterialTheme.typography.bodySmall.copy(lineHeight = 13.sp), maxLines = 3, minScale = 0.75f, color = Palette.Muted)
    }
}

/**
 * [n] things, [columns] to a line, in lines that run down the panel, as many whole lines as it has room for and each
 * at least [tall]: none is ever cut at the foot or off at a side. More than fit are on further pages; the page with
 * the one at [at] is the one shown, and the marks under it say which ([go]: a tap on a mark, to that page's first).
 */
@Composable
internal fun SideLines(n: Int, at: Int, columns: Int, tall: Dp, modifier: Modifier = Modifier, key: Any? = null, go: (Int) -> Unit = {}, item: @Composable (index: Int, on: Boolean) -> Unit) {
    // Over the first line the same room as between two lines: a ring never comes near the title above it.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
        val gap = 8.dp
        val marks = 12.dp
        val lines = (n + columns - 1) / columns
        // With every line in view there are no marks, and their room goes to the lines.
        val all = ((maxHeight + gap) / (tall + gap)).toInt().coerceAtLeast(1)
        val paged = lines > all
        val shown = if (paged) ((maxHeight - marks) / (tall + gap)).toInt().coerceAtLeast(1) else all
        val pages = (lines + shown - 1) / shown
        val turned = remember(key) { IntArray(1) }
        if (at >= 0) turned[0] = at / columns / shown
        val page = turned[0].coerceIn(0, (pages - 1).coerceAtLeast(0))
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (l in 0 until shown) {
                val line = page * shown + l
                // A line that is not there keeps its room, so the lines of a short last page are as tall as the others.
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until columns) {
                        val i = line * columns + c
                        Box(Modifier.weight(1f).fillMaxHeight()) { if (line < lines && i < n) androidx.compose.runtime.key(i) { item(i, i == at) } }
                    }
                }
            }
            if (paged) Box(Modifier.fillMaxWidth().height(marks), contentAlignment = Alignment.Center) {
                PageMarks(pages, page) { p -> go(p * shown * columns) }
            }
        }
    }
}

/** A picture with its name under it, as the panel's grids show a choice. */
@Composable
private fun SideCell(name: String, on: Boolean, accent: Color, inUse: Boolean, onTap: () -> Unit, ground: (@Composable () -> Unit)? = null, picture: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().testTag("side-cell").deckFocus(on, accent).clip(TileShape).background(if (on) Palette.Accent.copy(alpha = 0.24f) else Palette.Card.copy(alpha = 0.8f)).swallowTaps(onTap).padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(PictureShape), contentAlignment = Alignment.Center) {
            ground?.invoke()
            androidx.compose.runtime.CompositionLocalProvider(LocalStage provides true, LocalThumb provides true) { picture() }
        }
        Spacer(Modifier.height(3.dp))
        // The one in use says so beside its name, off the picture.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f, fill = false)) { ShrinkText(name, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.7f, color = if (on) Palette.Text else Palette.Muted) }
            if (inUse) InUseDot(accent, Modifier.testTag("side-in-use"), size = 10.dp)
        }
    }
}

/** Discover: one rail at a time by name, its cards two to a line. The home beside it wears the one in focus. */
@Composable
private fun SideDiscover(rails: List<StudioLooks.Rail>) {
    val ri = Studio.rail.coerceIn(0, (rails.size - 1).coerceAtLeast(0))
    val r = rails.getOrNull(ri) ?: return
    val at = (Studio.cardAt[r.id] ?: 0).coerceIn(0, (r.cards.size - 1).coerceAtLeast(0))
    val now = Store.allSettings.look
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ShrinkText(r.title, MaterialTheme.typography.titleMedium, maxLines = 1, minScale = 0.7f, color = Palette.Text) }
            PageMarks(rails.size, ri) { i -> Studio.tapCard(i, Studio.cardAt[rails[i].id] ?: 0) }
        }
        androidx.compose.runtime.key(r.id) {
            SideLines(r.cards.size, at, Studio.SIDE_COLUMNS, 58.dp, Modifier.weight(1f), go = { Studio.tapCard(ri, it) }) { i, on ->
                val c = r.cards[i]
                val spec = remember(c, now) { c.specFor(now) }
                val gives = remember(c, now) { c.change?.invoke(now) }
                SideCell(c.name, on, spec?.accent ?: Palette.Accent, c.inUse(now), { Studio.tapCard(ri, i) }) {
                    if (spec != null && gives != null) ThemeMiniature(gives, Modifier.fillMaxSize().graphicsLayer(), tile = 22.dp, spec = spec)
                    else FitGlyph(c.glyph, Palette.Accent)
                }
            }
        }
        SideAbout(r.cards.getOrNull(at)?.let { c -> c.detail.substringBefore('\n').ifBlank { c.sub } })
    }
}

/** A board: its knobs in one list down the panel, each with what it is set to. */
@Composable
private fun SideBoard(rows: List<SettingRow>, at: Int, title: String, glyph: Glyph, note: String) {
    Column(Modifier.fillMaxSize()) {
        // The parts are picked here: there is no room for them over the home.
        if (Studio.tab == Studio.Tab.Parts && at < 0) SlimRail() else SideHead(title, glyph)
        SideLines(rows.size, at, 1, 44.dp, Modifier.weight(1f), key = Studio.tab to Studio.spot, go = { i -> rows.getOrNull(i)?.let { Studio.focusKnob(it.en) } }) { i, on ->
            val r = rows[i]
            Row(
                Modifier.fillMaxSize().testTag("side-cell").deckFocus(on).clip(TileShape).background(if (on) Palette.Accent.copy(alpha = 0.24f) else Palette.Card.copy(alpha = 0.8f))
                    .swallowTaps { Studio.tapKnob(r.en) }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                r.icon?.let { GlyphChip(it, r.color, 26.dp, round = true); Spacer(Modifier.width(8.dp)) }
                Box(Modifier.weight(1f)) { ShrinkText(r.label, MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp), maxLines = 2, minScale = 0.8f, color = Palette.Text) }
                val value = r.shownValue.ifEmpty { r.aLabel }
                if (value.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    // A long value takes a second line before it loses a word.
                    Box(Modifier.widthIn(max = 120.dp)) { ShrinkText(value, MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp), maxLines = 2, minScale = 0.7f, color = Palette.textOn(r.color, Palette.Card), textAlign = TextAlign.End) }
                }
            }
        }
        SideAbout(rows.getOrNull(at)?.let { helpOf(it) } ?: note)
    }
}

/** A knob held: its options two to a line; the home beside them shows the one in focus. */
@Composable
private fun SideKnob(row: SettingRow) {
    val options = row.options ?: return
    val look = row.optionLook
    val art = row.optionArt
    val extra = row.pickerExtra
    // R2 adjusts a wallpaper that is a picture; the deck's own hints say so.
    val adjusts = remember(row, Studio.option) { options.getOrNull(Studio.option)?.first?.let { row.adjust?.invoke(it) } }
    ArtFraming.Offer(adjusts?.file, hint = false) { adjusts?.open?.invoke() }
    Column(Modifier.fillMaxSize()) {
        SideHead((if (row.en == RowPicker.ROW) RowPicker.heading() else null) ?: row.label, row.icon, row.color)
        SideLines(options.size + (if (extra != null) 1 else 0), Studio.option, Studio.SIDE_COLUMNS, 58.dp, Modifier.weight(1f), key = row.en, go = { Studio.tapOption(it) }) { i, on ->
            val o = options.getOrNull(i)
            if (o == null) SideCell(extra?.first.orEmpty(), on, row.color, false, { Studio.tapOption(i) }) { FitGlyph(Glyph.Plus, row.color) }
            else SideCell(o.second, on, row.color, o.first == row.selected, { Studio.tapOption(i) }, ground = { OwnGround() }) {
                when {
                    look != null -> look(o.first)
                    art != null -> FitPicture(most = 2.2f) { art(o.first, Palette.Text) }
                    else -> ShrinkText(o.second, MaterialTheme.typography.labelLarge, Modifier.padding(6.dp), maxLines = 2, minScale = 0.5f, color = Palette.Text)
                }
            }
        }
        SideAbout(options.getOrNull(Studio.option)?.first?.let { row.optionDetails?.get(it) } ?: helpOf(row))
    }
}

/** A dial held: its ladder, the arrows at its sides, what it is on under it. */
@Composable
private fun SideDial(row: SettingRow) {
    Column(Modifier.fillMaxSize()) {
        SideHead(row.label, row.icon, row.color)
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Mirrored with the row in right to left: each arrow points out, away from the dial.
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            ButtonHint(if (rtl) "▶" else "◀", "", row.color, onClick = { Studio.tapDial(-1) })
            Ladder(row, Modifier.weight(1f).fillMaxHeight(0.5f))
            ButtonHint(if (rtl) "◀" else "▶", "", row.color, onClick = { Studio.tapDial(1) })
        }
        ShrinkText(row.value, MaterialTheme.typography.titleMedium, Modifier.fillMaxWidth().padding(horizontal = 6.dp), maxLines = 1, minScale = 0.7f, color = Palette.Text)
        SideAbout(helpOf(row))
    }
}

/** Bar icons in a panel: the bar's buttons in its order, two to a line, the ones put away faint. */
@Composable
private fun SideBar(row: SettingRow) {
    val all = BarPicker.list()
    val at = all.indexOf(BarPicker.at).coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        SideHead(row.label, row.icon, row.color, part = row.value)
        SideLines(all.size, at, Studio.SIDE_COLUMNS, 58.dp, Modifier.weight(1f), key = row.en, go = { all.getOrNull(it)?.let { id -> Studio.tapBarIcon(id) } }) { i, on ->
            val id = all[i]
            val shown = BarPicker.shown(id)
            val ink by animateFloatAsState(if (shown) 1f else 0.35f, Motion.fade(160), label = "bar-icon")
            SideCell(SystemBar.item(id)?.title.orEmpty(), on, row.color, shown, { Studio.tapBarIcon(id) }) {
                FitPicture { Box(Modifier.graphicsLayer { alpha = ink }.testTag(PictureFit.INK)) { BarButton(id, 52.dp) } }
            }
        }
        SideAbout(helpOf(row))
    }
}

/** Choose dock apps in a panel: the dock's apps first, in their order and numbered, then every other app. */
@Composable
private fun SideDock(row: SettingRow) {
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val saved = io.github.zahakj.tandem.data.HomeStore.settings.dock
    val dock = Dock.pinned(ctx)
    val all = DockPicker.order(dock, DockPicker.apps.map { it.pkg })
    val at = all.indexOf(DockPicker.at).coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        SideHead(row.label, row.icon, row.color, part = Tx.p(R.plurals.home_play_dock_count, dock.size))
        SideLines(all.size, at, Studio.SIDE_COLUMNS, 58.dp, Modifier.weight(1f), key = row.en, go = { all.getOrNull(it)?.let { key -> Studio.tapDockApp(key) } }) { i, on ->
            val key = all[i]
            val docked = i < dock.size
            val name = DockPicker.label(ctx, key)
            SideCell(if (docked) listOf(Tx.numbers((i + 1).toString()), name).joinParts() else name, on, row.color, docked, { Studio.tapDockApp(key) }) {
                FitPicture { AppIcon(key, Modifier.size(52.dp).testTag(PictureFit.INK)) }
            }
        }
        SideAbout(helpOf(row))
    }
}

/** Setups: each as the home it gives, two to a line. */
@Composable
private fun SideSetups() {
    val cards = StudioLooks.setups()
    val at = Studio.setupAt.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    Column(Modifier.fillMaxSize()) {
        SideLines(cards.size, at, Studio.SIDE_COLUMNS, 58.dp, Modifier.weight(1f), go = { Studio.tapSetup(it) }) { i, on ->
            val k = cards[i]
            val spec = remember(k.key, k.look, k.theme) { k.look?.let { Themes.resolve(it) } ?: k.theme }
            SideCell(k.name, on, k.color, k.inUse(), { Studio.tapSetup(i) }) {
                if (k.look != null) LayoutPreview(k.layout, Modifier.fillMaxSize(), rounded = false, look = k.look, theme = spec)
                else LayoutPreview(k.layout, Modifier.fillMaxSize(), rounded = false, sketch = k.sketch, theme = k.theme)
                k.glyph?.let { g -> Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { FitGlyph(g, k.color) } }
            }
        }
        SideAbout(cards.getOrNull(at)?.let { c -> listOf(c.kind, c.detail).filter { it.isNotBlank() }.joinToString(" · ") })
    }
}
