package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.RowSpec
import kotlinx.coroutines.delay

/*
 * Home rows held in the Studio (RowPicker): the rows' names on the home as handles, along Console's tabs or down
 * Shelves' titles, and the deck's list of them, its + page and a row's own page.
 */

/** Thin dashes round a row that isn't there: a hidden one, or the one to add. */
private fun Modifier.dashedPill(color: Color, corner: Dp? = null): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    val r = corner?.toPx() ?: (size.height / 2)
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
}

/** An arrow of the handle in hand; [down] for Shelves, whose rows go up and down. Faint at the end it can't pass. */
@Composable
private fun HandleArrow(on: Color, ahead: Boolean, down: Boolean, can: Boolean) {
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val turn = if (down) (if (ahead) 90f else -90f) else if (ahead != mirrored) 0f else 180f
    Box(Modifier.size(12.dp).rotate(turn).graphicsLayer { alpha = if (can) 1f else 0.25f }) { GlyphIcon(Glyph.Chevron, on) }
}

/** One row's name as a handle: filled with arrows while it is in hand, a dot in its colour otherwise, dashed while hidden. */
@Composable
internal fun RowHandle(r: RowSpec, vertical: Boolean, modifier: Modifier = Modifier) {
    val held = RowPicker.page != RowPicker.Page.Add && r.id == RowPicker.at || r.id == RowPicker.trial?.id
    val tried = r.id == RowPicker.trial?.id
    val color = OwnRows.color(r)
    val fill = when { held -> Palette.Accent; r.hidden -> Color.Transparent; else -> Palette.NightDeep.copy(alpha = 0.72f) }
    val ink = when { held -> Palette.OnAccent; r.hidden -> Palette.Muted; else -> Palette.Text }
    val shown = RowPicker.onHome()
    val at = shown.indexOfFirst { it.id == r.id }
    Row(
        modifier.height(34.dp).testTag("row-handle:${r.id}").clip(CircleShape).background(fill).then(if (r.hidden && !held) Modifier.dashedPill(Palette.Muted.copy(alpha = 0.7f)) else Modifier)
            .swallowTaps { if (!tried) Studio.tapHomeRow(r.id) }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val arrows = held && !r.hidden && !tried
        when {
            arrows -> HandleArrow(ink, ahead = false, down = vertical, can = at > 0)
            r.hidden -> Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.EyeOff, ink) }
            else -> Box(Modifier.size(8.dp).clip(CircleShape).background(if (held) ink else color))
        }
        Text(OwnRows.title(r), Modifier.widthIn(max = 240.dp), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (arrows) HandleArrow(ink, ahead = true, down = vertical, can = at < shown.lastIndex)
    }
}

/** + after the rows. */
@Composable
private fun AddHandle() {
    val held = RowPicker.at == RowPicker.ADD || RowPicker.page == RowPicker.Page.Add
    Box(
        Modifier.size(34.dp).testTag("row-handle:+").clip(CircleShape).background(if (held) Palette.Accent else Palette.NightDeep.copy(alpha = 0.72f))
            .swallowTaps { Studio.tapHomeRow(RowPicker.ADD) },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Plus, if (held) Palette.OnAccent else Palette.Text) } }
}

/**
 * Handles in a line: on Console every row in place of the tabs; under Shelves' rows [hiddenOnly], the ones that aren't
 * there to have a title. + is at the end of either. [side]: the page's margin, inside the row so that its edge fades nothing.
 */
@Composable
internal fun RowHandles(side: Dp, modifier: Modifier = Modifier, hiddenOnly: Boolean = false) {
    val all = RowPicker.rows()
    val trial = RowPicker.trial
    val rows = if (hiddenOnly) all.filter { it.hidden } else all.filter { !it.hidden } + listOfNotNull(trial) + all.filter { it.hidden }
    val state = rememberLazyListState()
    val at = rows.indexOfFirst { it.id == RowPicker.shownId }
    KeepInView(state, if (at < 0) rows.size else at, room = 40.dp)
    LazyRow(
        modifier.fillMaxWidth().fadingEdges(state, horizontal = true, dpad = false), state = state, contentPadding = PaddingValues(horizontal = side),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(rows, key = { _, r -> r.id }) { _, r -> RowHandle(r, vertical = false, Modifier.animateItem()) }
        item("+") { AddHandle() }
    }
}

// --- The deck ---------------------------------------------------------------------------------------------------------

/** Home rows, held: the list, or the page the player went to from it. */
@Composable
internal fun HeldRows(libs: List<PlatformLibrary>) {
    when (RowPicker.page) {
        RowPicker.Page.Rows -> RowsList(libs)
        RowPicker.Page.Change -> RowFields()
        else -> RowPicks()
    }
}

/** Up to five of a row's games, to tell it by. */
private fun sample(r: RowSpec, libs: List<PlatformLibrary>): List<Game> = when (r.id) {
    GroupPaging.CONTINUE -> Collections.continuePlaying()
    GroupPaging.SYSTEMS -> libs.mapNotNull { Collections.visible(it.games).firstOrNull() }
    GroupPaging.COLLECTIONS -> Collections.home().mapNotNull { it.games.firstOrNull() }.distinctBy { it.key }
    else -> OwnRows.games(r)
}.take(5)

private val LineShape = RoundedCornerShape(16.dp)

@Composable
private fun RowsList(libs: List<PlatformLibrary>) {
    val rows = RowPicker.rows()
    val side = LocalSide.current
    val state = rememberLazyListState()
    val at = rows.indexOfFirst { it.id == RowPicker.at }
    KeepInView(state, if (at < 0) rows.size else at, room = 60.dp)
    val meta = io.github.zahakj.tandem.data.Store.meta
    LazyColumn(
        Modifier.fillMaxSize().fadingEdges(state, dpad = false), state = state,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        itemsIndexed(rows, key = { _, r -> r.id }) { i, r ->
            val games = remember(r, libs, meta) { sample(r, libs) }
            Row(
                Modifier.animateItem().fillMaxWidth().height(52.dp).testTag("row-line:${r.id}").deckFocus(i == at).clip(LineShape)
                    .background(Palette.Card.copy(alpha = if (i == at) 1f else 0.82f)).swallowTaps { Studio.tapHomeRow(r.id) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).graphicsLayer { alpha = if (r.hidden) 0.45f else 1f }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp)) { GlyphIcon(OwnRows.glyph(r), OwnRows.color(r)) }
                    Spacer(Modifier.width(12.dp))
                    Text(OwnRows.title(r), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // In a narrow panel the name comes first: two covers tell the row, and the name keeps its room.
                    games.take(if (side) 2 else 5).forEach { g -> Box(Modifier.padding(start = 6.dp).size(40.dp).clip(RoundedCornerShape(8.dp))) { GameCover(g, 40.dp, fill = true) } }
                }
                if (r.hidden) Box(Modifier.padding(start = 12.dp).size(18.dp)) { GlyphIcon(Glyph.EyeOff, Palette.Muted) }
            }
        }
        item("+") {
            val on = at < 0
            Row(
                Modifier.fillMaxWidth().height(44.dp).testTag("row-line:+").deckFocus(on).clip(LineShape).dashedPill(Palette.Muted.copy(alpha = if (on) 0f else 0.5f), 16.dp)
                    .swallowTaps { Studio.tapHomeRow(RowPicker.ADD) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Plus, Palette.Text) }
                Spacer(Modifier.width(10.dp))
                Text(Tx.s(R.string.look_homerow_add), style = MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1)
            }
        }
    }
}

/** What can be a row. Resting on one puts it on the home to look at; A keeps it. */
@Composable
private fun RowPicks() {
    val meta = io.github.zahakj.tandem.data.Store.meta
    val own = io.github.zahakj.tandem.data.OwnStore.data
    val rows = RowPicker.rows()
    val picks = remember(RowPicker.page, meta, own, rows) { RowPicker.picks() }
    LaunchedEffect(RowPicker.page, RowPicker.pick) { delay(180); RowPicker.tryPick() }
    // In a panel: whole lines, the further ones on pages with their marks, like every list there.
    if (LocalSide.current) {
        Column(Modifier.fillMaxSize()) {
            SideLines(picks.size, RowPicker.pick, StudioPlan.COLUMNS, 76.dp, Modifier.weight(1f), key = RowPicker.page, go = { RowPicker.show(it) }) { n, on ->
                val p = picks[n]
                val there = RowPicker.has(p)
                Column(
                    Modifier.fillMaxSize().testTag("side-cell").deckFocus(on).clip(LineShape).background(Palette.Card.copy(alpha = if (on) 1f else 0.82f)).swallowTaps { Studio.tapRowPick(n) }.padding(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(18.dp)) { GlyphIcon(p.glyph, p.color) }
                        Spacer(Modifier.weight(1f))
                        if (there) Box(Modifier.size(9.dp).clip(CircleShape).background(Palette.Accent))
                        else p.count?.let { Text(Tx.numbers(it.toString()), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1) }
                    }
                    Spacer(Modifier.weight(1f))
                    ShrinkText(p.title, MaterialTheme.typography.labelLarge, maxLines = 2, minScale = 0.75f, color = Palette.Text)
                }
            }
            SideAbout(if (RowPicker.page == RowPicker.Page.Add) Tx.s(R.string.look_homerow_rule_note) else null)
        }
        return
    }
    val lines = picks.chunked(StudioPlan.COLUMNS)
    val state = rememberLazyListState()
    KeepInView(state, RowPicker.pick / StudioPlan.COLUMNS, room = 60.dp)
    LazyColumn(
        Modifier.fillMaxSize().fadingEdges(state, dpad = false), state = state,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(lines, key = { _, l -> l.first().key }) { li, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEachIndexed { i, p ->
                    val n = li * StudioPlan.COLUMNS + i
                    val there = RowPicker.has(p)
                    Column(
                        Modifier.weight(1f).height(92.dp).testTag("row-pick:${p.key}").deckFocus(n == RowPicker.pick).clip(LineShape)
                            .background(Palette.Card.copy(alpha = if (n == RowPicker.pick) 1f else 0.82f)).swallowTaps { Studio.tapRowPick(n) }.padding(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp)) { GlyphIcon(p.glyph, p.color) }
                            Spacer(Modifier.weight(1f))
                            if (there) Box(Modifier.size(9.dp).clip(CircleShape).background(Palette.Accent))
                            else p.count?.let { Text(Tx.numbers(it.toString()), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1) }
                        }
                        Spacer(Modifier.weight(1f))
                        ShrinkText(p.title, MaterialTheme.typography.titleSmall, maxLines = 2, color = Palette.Text)
                    }
                }
                repeat(StudioPlan.COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (RowPicker.page == RowPicker.Page.Add) item("note") {
            Text(Tx.s(R.string.look_homerow_rule_note), Modifier.padding(start = 4.dp, top = 2.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

/** A row of the player's own: its name, rules or order, how many, and taking it away. */
@Composable
private fun RowFields() {
    val fields = RowPicker.fields()
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.forEachIndexed { i, f ->
            val on = i == RowPicker.pick
            val turns = f == RowPicker.Field.Sort || f == RowPicker.Field.Most
            Row(
                Modifier.fillMaxWidth().height(54.dp).testTag("row-field:${f.name}").deckFocus(on).clip(LineShape).background(Palette.Card.copy(alpha = if (on) 1f else 0.82f))
                    .swallowTaps { Studio.tapRowPick(i) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(RowPicker.title(f), style = MaterialTheme.typography.titleSmall, color = if (f == RowPicker.Field.Remove) Palette.Peach else Palette.Text, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (on && turns) HandleArrow(Palette.Text, ahead = false, down = false, can = true)
                Text(RowPicker.value(f), Modifier.widthIn(max = 300.dp), style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (on && turns) HandleArrow(Palette.Text, ahead = true, down = false, can = true)
            }
        }
    }
}

/** The buttons' words while Home rows is held: what A does, and L1 R1 and Y where they do something. */
@Composable
internal fun RowHints() {
    val r = RowPicker.row()
    when (RowPicker.page) {
        RowPicker.Page.Rows -> {
            if (r != null && !r.hidden) ButtonHint("L1 R1", Tx.s(R.string.studio_dock_move), Palette.Sky)
            ButtonHint("A", Tx.s(if (r == null) R.string.studio_dock_add else if (r.hidden) R.string.menus_keyboard_show else R.string.menus_keyboard_hide), Palette.Mint, onClick = { Studio.tapA() })
            if (r?.own == true) ButtonHint("Y", Tx.s(R.string.look_homerow_change), Palette.Butter, onClick = { RowPicker.change() })
        }
        RowPicker.Page.Change -> if (RowPicker.turns) ButtonHint("◀▶", Tx.s(R.string.look_homerow_change), Palette.Sky) else ButtonHint("A", Tx.s(R.string.settings_a_open), Palette.Mint, onClick = { Studio.tapA() })
        else -> ButtonHint("A", Tx.s(if (RowPicker.picks().getOrNull(RowPicker.pick)?.of != null) R.string.studio_dock_add else R.string.settings_a_open), Palette.Mint, onClick = { Studio.tapA() })
    }
    ButtonHint("B", Tx.s(if (RowPicker.page == RowPicker.Page.Rows) R.string.studio_dock_done else R.string.common_back), Palette.Lavender, onClick = { Studio.tapB() })
}
