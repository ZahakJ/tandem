package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.DeckGames
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.EsDeEmulators
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.LaunchSpec
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.RetroArchCores
import io.github.zahakj.tandem.PlayerChoices
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * One system's page, opened from a tile on the Systems screen: the system's art over its hero picture with the Show
 * in library switch, then everything else as cards you can see at once: its emulators with their app icons (A makes
 * one the default, or gets one that isn't installed), the screen its games start on, what the bottom screen shows
 * while they play, and its folders. No row hides its choices behind ‹ ›. B goes back to the tile.
 */

private val Gap = 10.dp
/** How far the cards fade out under the header and at the page's foot. */
private val PageFade = 18.dp
/** The cards' room reaches over the panel's padding, to its edge. */
private val PageBleed = 18.dp

/** The room kept round what is highlighted. */
private val PageRoom = 36.dp
/** An emulator's card: a name of two lines, that it is suggested (a star alone once it is the default), and what A does. */
private val EmuCard = 84.dp

/** On a small handheld's one screen: lower cards and a shorter fade, so the page opens on whole rows of emulators. */
private val EmuCardSmall = 68.dp
private val SmallFade = 8.dp
/** Over the first section's title, and under each title. */
private val PageTop: Dp
    @Composable get() = if (oneNarrow) 10.dp else 14.dp
private val TitleGap = 8.dp

private val emuHigh: Dp
    @Composable get() = (if (oneNarrow) EmuCardSmall else EmuCard) * textRoom

private val titleHigh: Dp
    @Composable get() = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }

/** No taller than the first section's title and as many whole rows of emulators as the room holds, with the highlight's room under them. */
@Composable
private fun Modifier.wholeEmulatorRows(): Modifier {
    val head = PageTop + titleHigh + TitleGap
    val row = emuHigh + Gap
    return layout { m, c ->
        val rows = if (c.hasBoundedHeight) (c.maxHeight - head.roundToPx()) / row.roundToPx() else 0
        val p = m.measure(if (rows > 0) c.copy(minHeight = 0, maxHeight = head.roundToPx() + rows * row.roundToPx()) else c)
        layout(p.width, p.height) { p.place(0, 0) }
    }
}

@Composable
internal fun SystemPage(e: SystemEntry, maxWidth: Dp, maxHeight: Dp, onChanged: () -> Unit, onAddFolder: () -> Unit) {
    val ctx = LocalContext.current
    val p = e.platform
    val color = e.color
    val config = SystemPrefs.config(p.id)
    val route = "system:${p.id}"
    // The one Tandem suggests first, then the installed ones (in platforms.json order otherwise); the default stays where
    // it is and is marked, so making another one the default never moves the card under the highlight.
    // A native port of one game (VitaPorts) is never a whole system's emulator: the picker offers it for its games.
    val players = p.players.filter { !io.github.zahakj.tandem.VitaPorts.isPort(it.packageName) }
    val default = if (p.isApps) null else players.firstOrNull()
    val shown = if (p.isApps) emptyList() else PlayerChoices.oneEdenDuo(p.listed.filter { !io.github.zahakj.tandem.VitaPorts.isPort(it.packageName) && (!io.github.zahakj.tandem.BananaNative.isVariant(it.packageName) || it in players) })
    val suggested = if (p.isApps) null else EmulatorsUi.suggested(ctx, p, shown)
    // Each keeps its number in the list, so its card is the same one wherever it stands.
    // One that isn't here is shown only when Tandem can get it, or the person's own list says where it is.
    val emus = PlayerChoices.onPage(shown, suggested) { it in players }.filter { it in players || it.component == LaunchSpec.ANY_APP || io.github.zahakj.tandem.Emulators.isInstalled(it.packageName) || it.ownPlace != null || EmulatorsUi.gets(ctx, it.packageName) }.map { IndexedValue(shown.indexOf(it), it) }
    val hasSecond = ScreenRoles.gamesHaveSecond
    val mode = GameCompanion.systemMode(p)
    val modes = GameCompanion.choices(DeckGames.suits(p.id, default?.packageName))
    // Which folders are there, looked up off the main thread (each is a file check).
    val folders = if (p.isApps) emptyList() else p.folders
    val there by produceState<Set<String>?>(null, folders) {
        value = withContext(Dispatchers.IO) { folders.filter { Library.folder(it).isDirectory }.toSet() }
    }
    val present = folders.filter { it in config.folders || there?.contains(it) == true }
    val absent = if (there == null) emptyList() else folders - present.toSet()

    val keys = buildList {
        emus.forEach { add("emu:${it.index}") }
        if (!p.isApps) add(OTHER_APP)
        add("show")
        if (hasSecond) {
            add("screen:top"); add("screen:bottom")
            modes.forEach { add("mode:${it.first}") }
        }
        if (!p.isApps) coverShapeChoices(p.id).forEach { add(coverShapeKey(it)) }
        present.forEach { add("f:$it") }
        if (absent.isNotEmpty()) add("absent")
        if (!p.isApps) add("add")
    }
    // Opens on the emulator in use, else on the suggested one (the first card), or Show in library for Android games.
    remember(route) { shown.indexOf(default).takeIf { it >= 0 && FocusMemory.get(route) == null }?.let { FocusMemory.remember(route, "emu:$it") } }
    val target = rememberFocusTarget(route, keys)
    @Composable fun Modifier.focusAs(k: String) = takesFocus(route, k, target == k)

    val panelWidth = maxWidth.coerceAtMost(980.dp)
    // The cards' room: the panel less its padding and the highlight's room on each side.
    val inner = panelWidth - 36.dp - FocusRoomSide * 2
    // Four across like the bottom screen's choices, so a row of cards reads as one deliberate band.
    val small = oneNarrow
    val columns = when { inner < 480.dp || small -> 2; ScreenRoles.alone && inner < 640.dp -> 3; else -> 4 }
    // With one screen nothing else says what a card cuts, and a folder has the most to say.
    val folderColumns = if (ScreenRoles.alone) (columns - 1).coerceAtLeast(2) else columns

    PanelSurface(Modifier.width(panelWidth).heightIn(max = maxHeight)) {
        Hero(e, Modifier.fillMaxWidth()) {
            ShowSwitch(config.enabled, Modifier.focusAs("show")) {
                SystemPrefs.updateSystem(p.id) { it.copy(enabled = !it.enabled) }
                Sounds.toggle(!config.enabled)
                Toasts.show(Tx.s(if (config.enabled) R.string.library_system_hidden else R.string.library_system_back, p.shortName))
                onChanged()
            }
        }
        Spacer(Modifier.height(8.dp))
        val scroll = rememberScrollState()
        val whole = remember { WholeRows() }.takeIf { small }
        whole?.Settles(scroll, Gap)
        // Into the panel's padding on both sides, or the glow of a highlighted card at a row's end is cut there.
        // Room above and below as long as the fade, so a card and its heading come in clear of it.
        CompositionLocalProvider(LocalWholeRows provides whole) { PaddedScrolling(if (small) Gap else PageRoom) { Box(Modifier.weight(1f, fill = false)) { Column(
            Modifier.then(if (small && !p.isApps) Modifier.wholeEmulatorRows() else Modifier).bleed(PageBleed).fadingEdges(scroll, length = if (small) SmallFade else PageFade).onPlaced { whole?.view = it }.verticalScroll(scroll).padding(start = FocusRoomSide + PageBleed, end = FocusRoomSide + PageBleed, top = PageTop, bottom = if (small) Gap else 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!p.isApps) {
                Section(
                    Tx.s(R.string.library_system_emulators), Palette.Butter,
                    when {
                        emus.isEmpty() -> Tx.s(R.string.library_system_emulators_none)
                        default == null -> Tx.s(R.string.library_system_emulators_none_installed)
                        else -> Tx.s(R.string.library_system_emulators_default)
                    }, scroll,
                ) {
                    CardGrid(columns) { cell ->
                        emus.forEach { (i, spec) ->
                            key(i) {
                                EmulatorCard(spec, installed = spec in players, coreMissing = RetroArchCores.needsDownload(spec), isDefault = spec == default, suggested = spec === suggested, Modifier.width(cell).focusAs("emu:$i")) {
                                    when {
                                        spec == default -> Toasts.show(Tx.s(R.string.library_system_already_plays, PlayerChoices.label(spec), p.shortName))
                                        spec in players -> {
                                            SystemPrefs.updateSystem(p.id) { it.copy(player = spec.name) }
                                            Sounds.confirm()
                                            Toasts.show(Tx.s(R.string.library_system_now_plays, PlayerChoices.label(spec), p.shortName))
                                        }
                                        RetroArchCores.needsDownload(spec) ->
                                            if (!Emulators.openApp(ctx, spec.packageName)) Toasts.show(Tx.s(R.string.getemu_cant_open, PlayerChoices.label(spec)))
                                        else -> if (!EmulatorsUi.get(ctx, spec.packageName, p.id) && !Emulators.openOwnPlace(ctx, spec)) Toasts.show(Tx.s(R.string.getemu_cant_open, PlayerChoices.label(spec)))
                                    }
                                }
                            }
                        }
                        // Any app of the user's as the system's default: a port, or an emulator not listed (OtherAppPicker.kt).
                        OtherAppCard(Modifier.width(cell).focusAs(OTHER_APP)) { Sounds.toggle(); OtherAppPicker.open(p) }
                    }
                    Column(Modifier.shownWhole()) { EsDeNotes(players, config.player, default, EsDeEmulators.report.left[p.id].orEmpty()) }
                }
            }
            if (hasSecond) {
                val single = SystemPrefs.data.singleScreen
                Section(Tx.s(R.string.library_system_start_on), Palette.Sky, Tx.s(if (single) R.string.library_system_start_single else R.string.library_system_start_note), scroll) {
                    Row(Modifier.fillMaxWidth().shownWhole(2).focusRow(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                        for (bottom in listOf(false, true)) {
                            ScreenCard(bottom, chosen = config.bottomScreen == bottom, Modifier.weight(1f).focusAs(if (bottom) "screen:bottom" else "screen:top")) {
                                if (config.bottomScreen != bottom) {
                                    SystemPrefs.updateSystem(p.id) { it.copy(bottomScreen = bottom) }
                                    Sounds.confirm()
                                }
                            }
                        }
                    }
                }
                Section(Tx.s(R.string.library_system_bottom), Palette.Lavender, Tx.s(R.string.library_system_bottom_note), scroll) {
                    Row(Modifier.fillMaxWidth().shownWhole(modes.size).focusRow(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                        modes.forEach { (m, label) ->
                            ModeCard(m, label, chosen = m == mode, Modifier.weight(1f).focusAs("mode:$m")) {
                                if (m != mode) {
                                    SystemPrefs.updateSystem(p.id) { it.copy(companion = m) }
                                    Sounds.confirm()
                                }
                            }
                        }
                    }
                }
            }
            if (!p.isApps) {
                Section(Tx.s(R.string.scrape_shape_title), Palette.Mint, Tx.s(R.string.scrape_shape_note), scroll) {
                    CoverShapeCards(p.id) { key -> Modifier.focusAs(key) }
                }
                Section(Tx.s(R.string.library_system_folders), Palette.Mint, Tx.s(R.string.library_system_folders_note, p.shortName), scroll) {
                    CardGrid(folderColumns) { cell ->
                        present.forEach { folder ->
                            key(folder) {
                                val dir = Library.folder(folder)
                                val added = folder in config.folders
                                FolderCard(
                                    dir.name, shortPath(dir), Tx.s(if (added) R.string.library_system_folder_added else R.string.library_system_folder_built_in), if (added) Palette.Peach else Palette.Mint,
                                    Glyph.Folder, Modifier.width(cell).focusAs("f:$folder"),
                                ) {
                                    if (!added) {
                                        Toasts.show(Tx.s(R.string.library_system_folder_games, shortPath(dir)))
                                    } else {
                                        SystemPrefs.updateSystem(p.id) { it.copy(folders = it.folders - folder) }
                                        onChanged()
                                        Undo.offer(Tx.s(R.string.library_system_folder_took_out, dir.name)) {
                                            SystemPrefs.updateSystem(p.id) { it.copy(folders = (it.folders + folder).distinct()) }
                                            onChanged()
                                        }
                                    }
                                }
                            }
                        }
                        if (absent.isNotEmpty()) {
                            // The usual names that aren't there, as one card: listing each made a wall of "Not there yet".
                            val names = absent.map { Library.folder(it).name }
                            FolderCard(
                                Tx.s(R.string.library_system_also_looks), Tx.list(names), Tx.s(R.string.library_system_not_there), Palette.Muted, Glyph.Search,
                                Modifier.width(cell).focusAs("absent"),
                            ) { Toasts.show(Tx.s(R.string.library_system_make_folder, shortPath(Library.folder(absent.first())), p.shortName)) }
                        }
                        FolderCard(
                            Tx.s(R.string.library_system_add_folder), Tx.s(R.string.library_system_add_folder_detail), Tx.s(R.string.library_system_add_folder_pick), Palette.Mint, Glyph.Plus,
                            Modifier.width(cell).focusAs("add"), onClick = onAddFolder,
                        )
                    }
                }
            }
        }
            if (whole != null) MoreAbove(whole, Modifier.matchParentSize())
        } } }
        if (whole != null) MoreBelow(whole)
    }
}

/** What is over the first whole row, and the title of the section it belongs to. */
@Composable
private fun MoreAbove(rows: WholeRows, modifier: Modifier) {
    // Where a cut row went the page would be bare: the title of the section you are in stands there, once the page rests.
    val high = titleHigh
    // Not before what stood there has gone, or the words lie over it.
    val gone by remember(rows) { derivedStateOf { rows.rest.value >= 1f } }
    val band = if (!rows.resting || !gone || rows.above == 0) 0.dp else with(LocalDensity.current) { rows.band.toDp() }
    val shown by animateFloatAsState(if (band >= high) 1f else 0f, Motion.timed(120), label = "more-above")
    if (band < high) return
    val part = rows.part
    Row(
        modifier.wrapContentHeight(Alignment.Top).padding(top = minOf(PageTop, (band - high) / 2)).height(high).padding(start = FocusRoomSide + 2.dp, end = 6.dp).graphicsLayer { alpha = shown },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (part != null) {
            Box(Modifier.size(8.dp).background(part.color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(part.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Text(Tx.p(R.plurals.library_more_above, rows.above), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, textAlign = TextAlign.End, maxLines = 1)
    }
}

/** What is under the last whole row, in the words of Get emulators. Its room is always kept, so nothing moves when it goes. */
@Composable
private fun MoreBelow(rows: WholeRows) {
    val n = rows.below
    Text(if (n > 0) Tx.p(R.plurals.start_more_below, n) else "", Modifier.fillMaxWidth().padding(end = 6.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, textAlign = TextAlign.End, maxLines = 1)
}

/** A titled group of cards, with a short note on what A does there. */
@Composable
private fun Section(title: String, color: Color, note: String?, scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    // A card taking the highlight brings its section's title in with it, in one scroll, so you always see which
    // section you're in (on its own a card scrolled in with its title left under the header).
    val clear = with(LocalDensity.current) { 48.dp.roundToPx() } // most of the fades at both ends
    val whole = LocalWholeRows.current
    val key = remember { Any() }
    DisposableEffect(whole) { onDispose { whole?.gone(key) } }
    val watched = if (whole == null) Modifier else Modifier.onGloballyPositioned { c -> whole.top(c)?.let { whole.parts[key] = WholeRows.Part(title, color, it, it + c.size.height) } }
    Column(Modifier.showsFromTop(room = { scroll.viewportSize - clear }).then(watched)) {
        Row(Modifier.shownWhole(room = 60.dp).padding(start = 2.dp, bottom = TitleGap).then(if (oneNarrow) Modifier.height(titleHigh) else Modifier), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (note != null) {
                Spacer(Modifier.width(10.dp))
                FitText(note, MaterialTheme.typography.labelMedium, color = Palette.Muted)
            }
        }
        content()
    }
}

/** The page's head: the system's hero picture (or its colour) behind its art, name, maker and game count. */
@Composable
private fun Hero(e: SystemEntry, modifier: Modifier, end: @Composable () -> Unit) {
    val p = e.platform
    val color = e.color
    val shape = RoundedCornerShape(20.dp)
    val small = oneNarrow
    Box(modifier.height(if (small) 72.dp else 112.dp).background(Brush.linearGradient(listOf(color.copy(alpha = 0.5f), Palette.Card)), shape)) {
        val hero = e.hero
        if (hero != null) {
            AsyncImage(
                rememberSizedRequest(hero, tilePx(640.dp)), null,
                Modifier.matchParentSize().graphicsLayer { clip = true; this.shape = shape; alpha = 0.7f }, contentScale = ContentScale.Crop,
            )
        }
        // Darker behind the words, so they read over any picture.
        Box(Modifier.matchParentSize().background(startGradient(listOf(Palette.Card.copy(alpha = 0.94f), Palette.Card.copy(alpha = 0.6f), Color.Transparent), isRtl), shape))
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SystemArt(e, if (small) 58.dp else 84.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (ScreenRoles.alone) NameText(p.name, MaterialTheme.typography.headlineSmall, minScale = 0.6f)
                else Text(p.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(e.maker, Tx.p(R.plurals.library_games, e.games.size)).joinParts("  ·  "),
                    style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            end()
        }
    }
}

/** Show in library as a switch: its state in words and a knob that slides. */
@Composable
private fun ShowSwitch(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.width(210.dp).height(58.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.3f)), glow = Palette.Mint, shape = RoundedCornerShape(18.dp), lifts = false, onClick = onClick) {
        Row(Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = 0.55f)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ShrinkText(Tx.s(R.string.library_system_show), MaterialTheme.typography.titleSmall)
                Text(if (on) Tx.s(R.string.common_on) else Tx.s(R.string.library_system_show_off), style = MaterialTheme.typography.labelMedium, color = if (on) Palette.Mint else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Toggle(on, Palette.Mint)
        }
    }
}

/** A card that is one of several choices: outlined and ticked in [color] while [chosen]. */
@Composable
private fun ChoiceCard(color: Color, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable (focused: Boolean) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    FocusCard(modifier, glow = color, shape = shape, lifts = false, onClick = onClick) { focused ->
        Box(
            Modifier.fillMaxSize().background(if (chosen) color.copy(alpha = 0.2f) else Palette.NightDeep.copy(alpha = 0.35f))
                .border(1.5.dp, if (chosen) color.copy(alpha = 0.85f) else Color.Transparent, shape),
        ) {
            content(focused)
            if (chosen) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).background(color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("✓", style = MaterialTheme.typography.labelMedium, color = Palette.OnAccent) }
            }
        }
    }
}

/** Top or bottom screen, with a little drawing of the two screens and the chosen one lit. */
@Composable
private fun ScreenCard(bottom: Boolean, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = Palette.Sky
    ChoiceCard(color, chosen, modifier.height(72.dp), onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            TwoScreens(lit = if (bottom) 1 else 0, color = if (chosen) color else Palette.Muted, Modifier.size(width = 40.dp, height = 46.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Tx.s(if (bottom) R.string.library_bottom_screen else R.string.library_top_screen), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                FitText(Tx.s(if (bottom) R.string.library_system_bottom_detail else R.string.library_system_top_detail), MaterialTheme.typography.labelMedium, color = Palette.Muted, minScale = 0.7f)
            }
        }
    }
}

/** The handheld's two screens, one above the other, the [lit] one (0 top, 1 bottom) filled. */
@Composable
private fun TwoScreens(lit: Int, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val gap = size.height * 0.1f
        val topH = size.height * 0.5f
        val botW = w * 0.78f
        val botH = size.height - topH - gap
        val r = CornerRadius(w * 0.1f)
        val stroke = Stroke(w * 0.05f)
        val rects = listOf(Offset(0f, 0f) to Size(w, topH), Offset((w - botW) / 2, topH + gap) to Size(botW, botH))
        rects.forEachIndexed { i, (at, sz) ->
            if (i == lit) drawRoundRect(color, at, sz, r) else drawRoundRect(color.copy(alpha = 0.6f), at, sz, r, style = stroke)
        }
    }
}

/** What the bottom screen shows while a game plays, as a card with its icon and a few words on it. */
@Composable
private fun ModeCard(mode: String, label: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = Palette.Lavender
    val (glyph, note) = when (mode) {
        GameCompanion.ART -> Glyph.Image to Tx.s(R.string.library_system_mode_art)
        GameCompanion.TANDEM -> Glyph.Sparkle to Tx.s(R.string.library_system_mode_tandem)
        GameCompanion.DARK -> Glyph.Battery to Tx.s(R.string.library_system_mode_dark)
        GameCompanion.DECK -> Glyph.Text to Tx.s(R.string.library_system_mode_deck)
        else -> Glyph.Screens to Tx.s(R.string.library_system_mode_emulator)
    }
    ChoiceCard(color, chosen, modifier.height(104.dp * textRoom), onClick) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            GlyphChip(glyph, if (chosen) color else Palette.Muted, size = 30.dp, round = true)
            Spacer(Modifier.weight(1f))
            ShrinkToFit(Modifier.fillMaxWidth(), alignment = Alignment.CenterStart) {
                Text(GameCompanion.shortLabel(mode), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            ShrinkText(note, MaterialTheme.typography.labelSmall, color = Palette.Muted)
        }
    }
}

/** An emulator: its app icon when installed, its name, and what A does (Default, Make default, Get it). */
@Composable
private fun EmulatorCard(spec: LaunchSpec, installed: Boolean, coreMissing: Boolean, isDefault: Boolean, suggested: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = when {
        isDefault -> Palette.Mint
        installed -> Palette.Butter
        else -> Palette.Peach
    }
    ChoiceCard(color, isDefault, modifier.height(emuHigh), onClick) { focused ->
        Row(Modifier.fillMaxSize().padding(start = rowIconInset, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (installed && spec.component != LaunchSpec.ANY_APP) {
                AppIcon(spec.packageName, Modifier.size(44.dp))
            } else {
                GlyphChip(if (installed) Glyph.Gamepad else Glyph.Download, color, size = 44.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = if (isDefault) 18.dp else 0.dp)) {
                // Too long for one line, an app and its core stand under each other: no line ends in a dot.
                val name = PlayerChoices.label(spec)
                FirstThatFits(Modifier, { Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1) }, { NameText(name.replace(" · ", "\n"), MaterialTheme.typography.titleSmall) })
                if (suggested && !isDefault) FitText("★ " + Tx.s(R.string.getemu_suggested), MaterialTheme.typography.labelMedium, color = Palette.Butter, minScale = 0.7f)
                Text(
                    when {
                        isDefault -> (if (suggested) "★ " else "") + Tx.s(R.string.library_system_emu_default)
                        // Quiet until highlighted: a loud "Make default" on every card drowned out the one in use.
                        installed -> Tx.s(if (focused) R.string.library_system_emu_make_default else if (EsDeEmulators.isFrom(spec)) R.string.menus_emu_src_esde else R.string.library_system_emu_installed)
                        coreMissing -> Tx.s(R.string.library_system_emu_get_core)
                        else -> spec.origin?.takeIf { it == io.github.zahakj.tandem.CocoonPlatforms.ORIGIN }?.let { Tx.s(R.string.library_system_emu_get_from, it) } ?: Tx.s(R.string.library_system_emu_get)
                    },
                    style = MaterialTheme.typography.labelMedium, color = if (installed && !isDefault && !focused) Palette.Muted else color,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val OTHER_APP = "emu:other"

/** The card after the emulators: picks any app of the user's to play the system's games in. */
@Composable
private fun OtherAppCard(modifier: Modifier, onClick: () -> Unit) {
    ChoiceCard(Palette.Sky, false, modifier.height(emuHigh), onClick) { _ ->
        Row(Modifier.fillMaxSize().padding(start = rowIconInset, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(Glyph.Plus, Palette.Sky, size = 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                FitText(Tx.s(R.string.menus_emu_other), MaterialTheme.typography.titleSmall)
                FitText(Tx.s(R.string.menus_emu_other_does), MaterialTheme.typography.labelMedium, color = Palette.Muted, minScale = 0.68f)
            }
        }
    }
}

/** A folder (or the card that adds one): its name, where it is, and what A does there. */
@Composable
private fun FolderCard(name: String, detail: String, state: String, color: Color, glyph: Glyph, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(modifier.height(72.dp), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = 0.35f)).padding(start = rowIconInset, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphChip(glyph, color, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).widthIn(min = 0.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FitText(detail, MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.8f)
                Text(state, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Cards [columns] to a row, each exactly a column wide, rows as tall as their tallest card. A FlowRow wrapped the
 * last card of every row early (a quarter of the row stood empty), so the grid places them itself.
 */
@Composable
private fun CardGrid(columns: Int, content: @Composable (cell: Dp) -> Unit) {
    val density = LocalDensity.current
    val whole = LocalWholeRows.current
    val at = remember { mutableFloatStateOf(0f) }
    val key = remember { Any() }
    // Each row's height and how many cards stand in it, as last measured.
    val tall = remember { ArrayList<Pair<Int, Int>>() }
    DisposableEffect(whole) { onDispose { whole?.gone(key) } }
    val watched = if (whole == null) Modifier else Modifier.onGloballyPositioned { c ->
        val y = whole.top(c) ?: return@onGloballyPositioned
        at.floatValue = y
        whole.at(key, y, tall, with(density) { Gap.roundToPx() })
    }.noTapWhere(whole) { y ->
        val gap = with(density) { Gap.roundToPx() }
        var top = 0f
        tall.any { (high, _) -> (y >= top && y < top + high && whole.seen(at.floatValue + top, high.toFloat()) < 0.5f).also { top += high + gap } }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = (maxWidth - Gap * (columns - 1)) / columns
        Layout({ content(cell) }, watched) { measurables, constraints ->
            val gap = Gap.roundToPx()
            val width = constraints.maxWidth
            val cellPx = (width - gap * (columns - 1)) / columns
            val rows = measurables.map { it.measure(Constraints.fixedWidth(cellPx)) }.chunked(columns)
            val heights = rows.map { row -> row.maxOf { it.height } }
            tall.clear(); rows.forEachIndexed { r, row -> tall += heights[r] to row.size }
            layout(width, heights.sum() + gap * (rows.size - 1).coerceAtLeast(0)) {
                var y = 0
                rows.forEachIndexed { r, row ->
                    val top = y
                    row.forEachIndexed { c, p ->
                        if (whole == null) p.placeRelative(c * (cellPx + gap), top)
                        else p.placeRelativeWithLayer(c * (cellPx + gap), top) { alpha = whole.seen(at.floatValue + top, heights[r].toFloat()) }
                    }
                    y += heights[r] + gap
                }
            }
        }
    }
}
