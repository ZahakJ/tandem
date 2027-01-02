package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetSize
import io.github.zahakj.tandem.data.WidgetStore

private const val ADD_ID = "+add"
private val ADD_TILE = Widget(ADD_ID, ADD_ID, WidgetSize.Small)

/** Bottom screen preview: about the real screen's shape (1080 x 1240). */
private val BOTTOM_PREVIEW = DpSize(300.dp, 344.dp)

/** The widget editor: both screens' layouts, live; A on a widget customizes it, L1/R1 switch screens. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WidgetsScreen() {
    Widgets.ensure(LocalContext.current)
    // With one screen there is only the home row to fill.
    val both = !ScreenRoles.oneScreen
    val tab = if (both) WidgetUi.editorTab else 0
    val area = if (tab == 0) WidgetArea.Top else WidgetArea.Bottom
    val routeKey = "widgets:$tab"
    val list = Widgets.list(area)
    val config = WidgetStore.config
    var resetArmed by remember { mutableStateOf(false) }
    val narrow = oneNarrow
    Column(Modifier.fillMaxSize()) { Row(Modifier.fillMaxWidth().weight(1f).padding(start = 22.dp, end = 22.dp, bottom = 10.dp)) {
        Column(Modifier.width(if (narrow) 216.dp else 236.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (both) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabChip(Tx.s(R.string.widgets_ed_top), tab == 0, Palette.Butter, Modifier.remembersFocus(routeKey, "tab0", false)) { WidgetUi.editorTab = 0 }
                TabChip(Tx.s(R.string.widgets_ed_bottom), tab == 1, Palette.Sky, Modifier.remembersFocus(routeKey, "tab1", false)) { WidgetUi.editorTab = 1 }
            }
            Text(
                if (tab == 0) Tx.s(R.string.widgets_ed_top_about)
                else Tx.s(R.string.widgets_ed_bottom_about),
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
            )
            SideRow(Tx.s(R.string.widgets_ed_add), null, routeKey, "add", list.isEmpty(), Palette.Mint) { WidgetUi.openGallery(area) }
            if (tab == 0) {
                val sideFocus = { Selection.current = Selected.Home; WidgetUi.focused = null }
                SwitchCard(Tx.s(R.string.widgets_ed_show_home), null, config.homeEnabled, Palette.Butter, Modifier.remembersFocus(routeKey, "home", false), onFocus = sideFocus) {
                    WidgetStore.update { it.copy(homeEnabled = !it.homeEnabled) }
                }
                SegmentRow(
                    Tx.s(R.string.widgets_ed_rows), null, listOf(Tx.s(R.string.widgets_ed_rows_auto), Tx.s(R.string.widgets_ed_rows_one), Tx.s(R.string.widgets_ed_rows_two)), config.homeRows.coerceIn(0, 2), Palette.Butter,
                    Modifier.remembersFocus(routeKey, "rows", false), trackWidth = null, onFocus = sideFocus,
                ) { i -> WidgetStore.update { it.copy(homeRows = i) } }
            }
            SideRow(if (resetArmed) Tx.s(R.string.widgets_ed_reset_again) else Tx.s(R.string.widgets_ed_reset), null, routeKey, "reset", false, Palette.Peach) {
                if (!resetArmed) { resetArmed = true; return@SideRow }
                resetArmed = false
                WidgetStore.update { it.copy(widgets = null) }
                Toasts.show(Tx.s(R.string.widgets_ed_reset_done))
            }
            if (!ScreenRoles.alone) Spacer(Modifier.weight(1f))
            // Onto a second line before a word is squeezed.
            if (!ScreenRoles.alone) FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ButtonHint("A", Tx.s(R.string.widgets_ed_customize), Palette.Mint)
                ButtonHint("Y", Tx.s(R.string.widgets_ed_options), Palette.Butter, glyph = Glyph.Menu)
            }
            if (both && !ScreenRoles.alone) HintRow(0.dp, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PairHint("L1", "R1", Tx.s(R.string.widgets_ed_switch), Palette.Muted)
            }
            if (!ScreenRoles.alone && !hintsHere()) ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle(if (tab == 0) Tx.s(R.string.widgets_ed_home) else Tx.s(R.string.widgets_ed_bottom), if (tab == 0) Palette.Butter else Palette.Sky)
            if (tab == 0) {
                if (!config.homeEnabled) Text(Tx.s(R.string.widgets_ed_row_off), style = MaterialTheme.typography.labelMedium, color = Palette.Peach)
                val placed = Widgets.pack(list + ADD_TILE, WidgetArea.Top, Widgets.homeRows(list))
                val rowScroll = rememberScrollState()
                // No row with two ends: what stands beside it (add, rows, reset) is one step on from the first widget.
                // On a small screen the row is drawn smaller, so its widest widget is whole.
                val widest = span(placed.maxOf { it.w }, TOP_CELL_W, TOP_GAP) + FocusRoomSide * 2
                BoxWithConstraints { SmallerBy(if (narrow) minOf(1f, maxWidth / widest) else 1f) {
                Box(Modifier.fillMaxWidth().fadingEdges(rowScroll, horizontal = true).focusGroup().horizontalScroll(rowScroll).padding(horizontal = FocusRoomSide, vertical = FocusRoom)) {
                    PackedGrid(placed, TOP_CELL_W, TOP_CELL_H, TOP_GAP) { p, m -> EditorTile(p, WidgetArea.Top, routeKey, list.firstOrNull()?.id == p.widget.id, m) }
                }
                } }
                if (list.isEmpty()) PipNote(Tx.s(R.string.widgets_ed_none), Tx.s(R.string.widgets_ed_none_detail), mood = 1)
            } else {
                val gap = 10.dp
                val (cw, ch) = bottomCell(BOTTOM_PREVIEW.width, gap, gap)
                val placed = Widgets.pack(list + ADD_TILE, WidgetArea.Bottom)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier.size(BOTTOM_PREVIEW).clip(RoundedCornerShape(24.dp)).background(Palette.NightDeep)
                            .border(2.dp, Palette.CardHigh, RoundedCornerShape(24.dp)),
                    ) {
                        val previewScroll = rememberScrollState()
                        Column(Modifier.fillMaxSize().fadingEdges(previewScroll).verticalScroll(previewScroll).padding(gap)) {
                            if (list.isEmpty()) {
                                Text(Tx.s(R.string.widgets_ed_greeting), Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, textAlign = TextAlign.Center)
                            }
                            PackedGrid(placed, cw, ch, gap) { p, m -> EditorTile(p, WidgetArea.Bottom, routeKey, list.firstOrNull()?.id == p.widget.id, m) }
                        }
                    }
                }
            }
        }
    }
        if (ScreenRoles.alone) OwnFoot {
            ButtonHint("A", Tx.s(R.string.widgets_ed_customize), Palette.Mint)
            ButtonHint("Y", Tx.s(R.string.widgets_ed_options), Palette.Butter, glyph = Glyph.Menu)
            if (both) ButtonHint("L1 R1", Tx.s(R.string.widgets_ed_switch), Palette.Muted)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        }
    }
}

/** [content] drawn smaller by [scale], text and all, keeping its proportions. */
@Composable
private fun SmallerBy(scale: Float, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides if (scale == 1f) d else androidx.compose.ui.unit.Density(d.density * scale, d.fontScale), content = content)
}

/** A widget in the editor: a live, non-interactive preview; A opens its options, move mode moves it. */
@Composable
private fun EditorTile(p: Placed, area: WidgetArea, routeKey: String, first: Boolean, m: Modifier) {
    val w = p.widget
    if (w.id == ADD_ID) {
        FocusFrame(
            m.remembersFocus(routeKey, "addtile", false), accent = Palette.Mint,
            onFocus = { FocusMemory.remember(routeKey, "addtile"); Selection.current = Selected.Home },
            onBlur = {}, onClick = { WidgetUi.openGallery(area) },
        ) { focused, _ ->
            Column(Modifier.fillMaxSize().background(Palette.Mint.copy(alpha = if (focused) 0.16f else 0.07f)), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("+", style = MaterialTheme.typography.displaySmall, color = Palette.Mint)
                Text(Tx.s(R.string.widgets_ed_add_tile), style = MaterialTheme.typography.labelLarge, color = Palette.Mint)
            }
        }
        return
    }
    val kind = Widgets.kind(w) ?: return
    val key = "w:${w.id}"
    FocusFrame(
        m.movable(w.id, area).remembersFocus(routeKey, key, first),
        accent = kind.accent, drawSurface = false,
        onFocus = {
            WidgetUi.focused = w.id; WidgetUi.focusedArea = area; WidgetUi.focusedInEditor = true
            FocusMemory.remember(routeKey, key); Selection.current = Selected.Home
        },
        onBlur = { if (WidgetUi.focused == w.id) WidgetUi.focused = null },
        onClick = { WidgetUi.openMenu(w.id, area, inEditor = true) },
    ) { focused, _ ->
        WidgetView(w, p.size, Modifier.fillMaxSize(), area, interactive = false)
        if (WidgetUi.moving == w.id) {
            // The widget's own colour, deepened, while it moves: no grey veil.
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.lerp(kind.accent, Palette.NightDeep, 0.7f).copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Pill(Tx.s(R.string.widgets_ed_moving), Palette.Butter, Modifier.darkChip(MarkShape))
            }
        } else if (focused) {
            Pill(kind.label(w), kind.accent, Modifier.align(Alignment.BottomEnd).padding(6.dp).darkChip(MarkShape))
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.height(32.dp), glow = color, shape = ButtonShape, onFocus = { Selection.current = Selected.Home }, onClick = onClick) {
        Box(
            Modifier.fillMaxHeight().background(if (selected) color.copy(alpha = 0.85f) else color.copy(alpha = 0.14f)).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Palette.NightDeep else color, maxLines = 1) }
    }
}

@Composable
private fun SideRow(label: String, value: String?, routeKey: String, key: String, first: Boolean, color: Color, onClick: () -> Unit) {
    FocusCard(
        Modifier.fillMaxWidth().remembersFocus(routeKey, key, first), glow = color, shape = RoundedCornerShape(16.dp), lifts = false,
        onFocus = { FocusMemory.remember(routeKey, key); Selection.current = Selected.Home; WidgetUi.focused = null },
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = if (oneNarrow) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (value != null) ValueChip(value, color)
        }
    }
}

/** An action in the widget menu, shaped like the choice cards above it; its value (if any) in a chip. */
@Composable
private fun OptionRow(label: String, value: String?, routeKey: String, key: String, first: Boolean, color: Color = Palette.Mint, onClick: () -> Unit) {
    FocusCard(Modifier.fillMaxWidth().remembersFocus(routeKey, key, first), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = if (color == Palette.Peach) color else Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) ValueChip(value, color)
        }
    }
}

/**
 * One of a widget's choices: a switch for on and off, otherwise every option side by side under its name, the
 * chosen one lit (Left and Right move it, A steps round).
 */
@Composable
private fun ChoiceOption(label: String, values: List<String>, labels: List<String>, current: String, routeKey: String, key: String, first: Boolean, color: Color, side: Modifier, set: (String) -> Unit) {
    val focus = Modifier.remembersFocus(routeKey, key, first)
    if (values == listOf("on", "off")) {
        SwitchCard(label, null, current == "on", color, focus) { set(if (current == "on") "off" else "on") }
    } else {
        SegmentRow(label, null, labels, values.indexOf(current).coerceAtLeast(0), color, side.then(focus), trackWidth = null) { i -> set(values[i]) }
    }
}


/** A widget drawn at its real size in [area], shrunk to fit [box]. */
@Composable
fun ScaledPreview(w: Widget, size: WidgetSize, area: WidgetArea, box: DpSize) {
    val (cw, ch) = if (area == WidgetArea.Top) TOP_CELL_W to TOP_CELL_H else bottomCell(420.dp, 16.dp, 12.dp)
    val gap = if (area == WidgetArea.Top) TOP_GAP else 12.dp
    val (fw, fh) = Widgets.footprint(size, area)
    val wd = span(fw, cw, gap)
    val hd = span(fh, ch, gap)
    val scale = minOf(box.width / wd, box.height / hd, 1f)
    Box(Modifier.size(box), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(wd, hd).graphicsLayer { scaleX = scale; scaleY = scale }) {
            WidgetView(w, size, Modifier.fillMaxSize(), area, interactive = false)
        }
    }
}

/** Y on a widget (or A in the editor): size, screen, the widget's own settings, move and remove. */
@Composable
fun WidgetMenu() {
    var shownId by remember { mutableStateOf<String?>(null) }
    WidgetUi.menuFor?.let { shownId = it }
    OverlayPanel(WidgetUi.menuFor != null, onClose = { WidgetUi.close() }) {
        val w = shownId?.let { Widgets.byId(it) } ?: return@OverlayPanel
        val kind = Widgets.kind(w) ?: return@OverlayPanel
        val area = WidgetUi.menuArea
        val key = "overlay:wmenu:${WidgetUi.popupGen}"
        val others = Widgets.list(area).size
        // The style the highlight is on: the large picture wears it until the highlight leaves the styles.
        var tried by remember(WidgetUi.popupGen) { mutableStateOf<WidgetStyle?>(null) }
        // The highlighted row, where Left and Right change it.
        var sideways by remember(WidgetUi.popupGen) { mutableStateOf<String?>(null) }
        fun side(row: String): Modifier = Modifier.onFocusChanged { if (it.hasFocus) sideways = row else if (sideways == row) sideways = null }
        PanelSurface(Modifier.width(720.dp).heightIn(max = 450.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(250.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KindSign(kind.icon, MaterialTheme.typography.headlineSmall, kind.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(kind.label(w), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(kind.blurb, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.testTag("widget-preview").clip(RoundedCornerShape(18.dp)).background(Palette.NightDeep.copy(alpha = 0.6f))) {
                        WidgetPicture(remember(w, tried) { tried?.let { WidgetStyles.wear(w, kind, it) } ?: w }, area, DpSize(250.dp, 180.dp))
                    }
                    HintRow(10.dp, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Left and Right change a row with its choices side by side; all else is chosen with A.
                        if (sideways != null) ButtonHint("◀▶", Tx.s(R.string.widgets_ed_choose), Palette.Butter)
                        else ButtonHint("A", Tx.s(R.string.widgets_ed_choose), Palette.Mint)
                        ButtonHint("B", Tx.s(R.string.widgets_ed_done), Palette.Lavender)
                    }
                }
                val options = rememberScrollState()
                // Scrolls with soft ends; the padding is room for the highlighted row to grow, lift and glow.
                Column(Modifier.weight(1f).fadingEdges(options).verticalScroll(options).padding(vertical = 14.dp, horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    // On the icon grid the size is the cells it covers, and it stays where it was put.
                    val onGrid = w.place == WidgetPlace.Grid
                    val styled = kind.styles.size > 1 && w.options[Stickers.FILE] == null
                    if (styled) StyleRow(w, kind, area, key) { tried = it }
                    // Every size, place and option shows all its choices, the chosen one lit.
                    if (onGrid && GridWidgets.spansFor(w, kind).size > 1) {
                        val gridKey = GridWidgets.key(w.id)
                        val spans = GridWidgets.spansFor(w, kind)
                        SegmentRow(
                            Tx.s(R.string.widgets_ed_size), Tx.s(R.string.widgets_ed_size_help), spans.map { it.label }, spans.indexOf(GridWidgets.span(gridKey)), Palette.Butter,
                            side("size").remembersFocus(key, "size", !styled), trackWidth = null,
                            ready = { i -> GridWidgets.roomFor(gridKey, spans[i]) },
                        ) { i -> GridWidgets.resize(gridKey, spans[i]) }
                    } else if (!onGrid && WidgetStyles.sizes(w, kind).size > 1) {
                        val sizes = WidgetStyles.sizes(w, kind)
                        SegmentRow(
                            Tx.s(R.string.widgets_ed_size), null, sizes.map { it.label }, sizes.indexOf(w.size), Palette.Butter,
                            side("size").remembersFocus(key, "size", !styled), trackWidth = null,
                        ) { i -> Widgets.setSize(w.id, sizes[i]) }
                    }
                    if (!onGrid && !ScreenRoles.oneScreen) {
                        val places = WidgetPlace.entries.filter { it != WidgetPlace.Grid }
                        SegmentRow(
                            Tx.s(R.string.widgets_ed_show_on), null, places.map { it.label }, places.indexOf(w.place), Palette.Sky,
                            side("place").remembersFocus(key, "place", !styled && kind.sizes.size <= 1), trackWidth = null,
                        ) { i -> Widgets.setPlace(w.id, places[i]) }
                    }
                    if (styled && WidgetStyles.of(w, kind)?.tint == true && kind.styleKey == "style") ColorRow(w, kind, area, key)
                    for (opt in kind.options.filter { it.shownFor(w) }) {
                        ChoiceOption(
                            opt.label, opt.choices.map { it.first }, opt.choices.map { it.second }, opt.value(w),
                            key, "opt:${opt.key}", false, kind.accent, side("opt:${opt.key}"),
                        ) { v -> Widgets.setOption(w.id, opt.key, v) }
                    }
                    kind.actions(w).forEachIndexed { i, a ->
                        OptionRow(a.label, a.value, key, "act:$i", false, a.color) { a.run(); if (a.closes) WidgetUi.close() else if (a.refocus) WidgetUi.refocus() }
                    }
                    if (others > 1 && Widgets.isOn(area, w)) {
                        OptionRow(Tx.s(R.string.widgets_ed_move), null, key, "move", false, Palette.Lavender) { WidgetUi.startMoving(w.id, area) }
                    }
                    if (!WidgetUi.menuInEditor && !onGrid) {
                        OptionRow(Tx.s(R.string.widgets_ed_all), null, key, "editor", false, Palette.Lavender) {
                            WidgetUi.close()
                            WidgetUi.editorTab = if (area == WidgetArea.Top) 0 else 1
                            FocusMemory.remember("widgets:${WidgetUi.editorTab}", "w:${w.id}")
                            Nav.go(Route.Widgets)
                        }
                    }
                    // Removing can be undone (the toast offers it), so it asks nothing first.
                    OptionRow(Tx.s(R.string.widgets_ed_remove), null, key, "remove", false, Palette.Peach) {
                        WidgetUi.close()
                        if (onGrid) GridWidgets.remove(GridWidgets.key(w.id)) else {
                            val at = io.github.zahakj.tandem.data.WidgetStore.widgets.indexOfFirst { it.id == w.id }
                            Widgets.remove(w.id)
                            Undo.offer(Tx.s(R.string.widgets_removed, kind.label(w))) {
                                io.github.zahakj.tandem.data.WidgetStore.updateWidgets { list ->
                                    if (list.any { it.id == w.id }) list else list.toMutableList().apply { add(at.coerceIn(0, size), w) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every kind of widget with a live preview; A adds it to the screen being edited. */
@Composable
fun WidgetGallery() {
    var area by remember { mutableStateOf(WidgetArea.Top) }
    WidgetUi.gallery?.let { area = it }
    OverlayPanel(WidgetUi.gallery != null, onClose = { WidgetUi.close() }) {
        val key = "overlay:wgallery:${WidgetUi.popupGen}"
        val picks = remember(WidgetUi.popupGen) { StylePicks() }
        var lit by remember(WidgetUi.popupGen) { mutableStateOf(WidgetKinds.all.first()) }
        // L2 / R2: the lit widget in its next style, as it will be added.
        InterceptButtons(WidgetUi.gallery != null && TextEntry.request == null, front = true) { b ->
            if (b != io.github.zahakj.tandem.Button.L2 && b != io.github.zahakj.tandem.Button.R2) return@InterceptButtons false
            if (picks.step(lit, if (b == io.github.zahakj.tandem.Button.R2) 1 else -1)) Sounds.select()
            true
        }
        PanelSurface(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Tx.s(R.string.widgets_ed_add_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(10.dp))
                if (!ScreenRoles.oneScreen) Pill(if (area == WidgetArea.Top) Tx.s(R.string.widgets_ed_top) else Tx.s(R.string.widgets_ed_bottom), if (area == WidgetArea.Top) Palette.Butter else Palette.Sky)
                Spacer(Modifier.weight(1f))
                PairHint("L2", "R2", Tx.s(R.string.widgets_opt_style), Palette.Muted)
                Spacer(Modifier.width(12.dp))
                ButtonHint("A", Tx.s(R.string.widgets_ed_add_hint), Palette.Mint)
                Spacer(Modifier.width(12.dp))
                ButtonHint("B", Tx.s(R.string.common_close), Palette.Lavender)
            }
            Spacer(Modifier.height(6.dp))
            val gallery = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Adaptive(214.dp),
                Modifier.fadingEdges(gallery),
                state = gallery,
                contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(WidgetKinds.all, key = { it.id }) { kind ->
                    val ok = kind.available()
                    FocusCard(
                        Modifier.height(186.dp).remembersFocus(key, kind.id, kind == WidgetKinds.all.first()),
                        glow = kind.accent,
                        onFocus = { lit = kind },
                        onClick = {
                            if (!ok) {
                                Toasts.show(kind.needs ?: Tx.s(R.string.widgets_not_available))
                                if (kind.id == "achievements") { WidgetUi.close(); raSignIn() }
                                return@FocusCard
                            }
                            // An Android widget is picked from the installed apps first (AppWidgets.kt).
                            if (kind === AppWidgetKind) { WidgetUi.close(); AppWidgetUi.pick(AppWidgetTarget.Area(area)); return@FocusCard }
                            val w = Widgets.add(kind, area, picks.size(kind), picks.options(kind))
                            FocusMemory.remember("widgets:${if (area == WidgetArea.Top) 0 else 1}", "w:${w.id}")
                            WidgetUi.close()
                            Toasts.show(Tx.s(R.string.widgets_ed_added, kind.name))
                        },
                    ) {
                        Column(Modifier.fillMaxSize().padding(10.dp)) {
                            Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                // Not available yet: the preview is faded back, rather than covered with a dark veil.
                                Box(Modifier.graphicsLayer { alpha = if (ok) 1f else 0.35f }) {
                                    ScaledPreview(Widget("preview-${kind.id}", kind.id, picks.size(kind), options = picks.options(kind)), picks.size(kind), area, DpSize(190.dp, 104.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                KindSign(kind.icon, MaterialTheme.typography.titleSmall, kind.accent)
                                Spacer(Modifier.width(6.dp))
                                Text(kind.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                // The style it will have, once another than the usual one is picked.
                                picks.of(kind)?.takeIf { it !== kind.styles.first() }?.let { Text(it.name, style = MaterialTheme.typography.labelMedium, color = Palette.readable(kind.accent), maxLines = 1) }
                                if (!ok) Pill(Tx.s(R.string.widgets_ed_needs_sign_in), Palette.Peach)
                            }
                            Text(kind.blurb, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
