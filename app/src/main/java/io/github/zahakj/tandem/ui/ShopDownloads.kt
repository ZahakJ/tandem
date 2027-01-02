package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PrivateMode
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.Job
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.Stage
import io.github.zahakj.tandem.remote.Trouble
import io.github.zahakj.tandem.remote.Waits
import java.io.File

/** The game a download is of, from the PC's list or, once it is here, the library. */
private fun gameOf(j: Job): Game? = Libraries.byKey(j.key)?.takeIf { it.remote == null } ?: PcGames.games[j.system]?.firstOrNull { it.remote?.path == j.id }

/**
 * The downloads: one row a game, the one coming now on top of the line, with a bar that fills under its name. A does the one
 * thing that helps now ([step]) and the highlighted row says which; Y has the rest.
 */
@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    val route = Route.Tool(ShopUi.DOWNLOADS).key
    val jobs = PcGames.jobs
    var at by remember { mutableStateOf(FocusMemory.get(route)) }
    val open = jobs.any { it.open }
    val held = jobs.any { it.stage == Stage.Paused || it.stage == Stage.Failed }
    val done = jobs.any { it.stage == Stage.Done }
    val chips = listOfNotNull("pause".takeIf { open }, "resume".takeIf { held && !open }, "clear".takeIf { done })
    val target = rememberFocusTarget(route, jobs.map { it.id } + chips)
    InterceptButtons(toolActive(ShopUi.DOWNLOADS)) { b ->
        if (b == Button.Y) { ShopUi.menuFor = FocusMemory.get(route); true } else false
    }
    if (jobs.isEmpty()) {
        LaunchedEffect(Unit) { Selection.current = Selected.Home }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyNote(Tx.s(R.string.shop_downloads_empty), Tx.s(R.string.shop_open), Modifier.takesFocus(route, "shop", rememberFocusTarget(route, listOf("shop")) != null), mood = 1) { if (!Nav.back()) ShopUi.open() }
        }
    } else {
        val state = rememberRouteListState(route)
        KeepsPlace(route, target, { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }) { state.scrollToItem(it.first, it.second) }
        KeepInView(state, jobs.indexOfFirst { it.id == target }.let { if (it < 0) -1 else it + 1 })
        LazyColumn(
            Modifier.fillMaxSize().fadingEdges(state), state = state,
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 12.dp, bottom = FocusRoom), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("head") {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRow(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(Tx.s(R.string.shop_downloads), style = MaterialTheme.typography.headlineSmall, color = Palette.Text, maxLines = 1)
                        // Said where the wait is, so nobody keeps the screens on for it.
                        if (open && jobs.none(ShopWords::held)) Text(Tx.s(R.string.shop_screens_off), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (open) PillButton(Tx.s(R.string.shop_pause_all), Palette.Butter, Modifier.takesFocus(route, "pause", target == "pause")) { PcGames.pauseAll() }
                    if (held && !open) PillButton(Tx.s(R.string.shop_resume_all), Palette.Mint, Modifier.takesFocus(route, "resume", target == "resume")) { PcGames.resumeAll() }
                    if (done) PillButton(Tx.s(R.string.shop_clear), Palette.Lavender, Modifier.takesFocus(route, "clear", target == "clear")) { PcGames.clearDone(); Nav.focusTick++ }
                }
            }
            items(jobs, key = { it.id }) { j ->
                val g = gameOf(j)
                DownloadRow(j, g, Modifier.takesFocus(route, j.id, j.id == target), lit = j.id == at, onFocus = { at = j.id; show(ctx, j, g) }) { step(ctx, j, g)?.run?.invoke() }
            }
        }
        // The other screen keeps up with the highlighted download.
        val lit = jobs.firstOrNull { it.id == at }
        LaunchedEffect(lit?.stage, lit?.trouble, lit?.let(ShopWords::stage)?.takeIf { lit.stage != Stage.Running || ShopWords.held(lit) }) { lit?.let { show(ctx, it, gameOf(it)) } }
    }
}

/** Y on a download: composed in the app root, over the screen it blurs (App.kt). */
@Composable
fun DownloadMenu() {
    val ctx = LocalContext.current
    val jobs = PcGames.jobs
    val m = ShopUi.menuFor?.let { id -> jobs.firstOrNull { it.id == id } }
    ActionMenuHost(m != null, onClose = { ShopUi.menuFor = null; Nav.focusTick++ }) spec@{
        val j = rememberLatest(m) ?: return@spec null
        val close = { ShopUi.menuFor = null; Nav.focusTick++ }
        val actions = buildList {
            // First what A does, then the rest.
            step(ctx, j, gameOf(j))?.let { s -> add(MenuAction("step", s.label, s.glyph, s.color) { close(); s.run() }) }
            if (j.stage == Stage.Failed && fix(ctx, j) != null) add(MenuAction("again", Tx.s(R.string.shop_try_again), Glyph.Refresh, Palette.Mint) { close(); PcGames.retry(j) })
            if (j.open && PcGames.waits(j) == Waits.Pc) add(MenuAction("connect", Tx.s(R.string.shop_fix_connect), Glyph.Swap, Palette.Sky) { close(); ShopConnect.reopen() })
            if (ShopWords.held(j)) add(MenuAction("pause", Tx.s(R.string.shop_pause), Glyph.Pause, Palette.Butter) { close(); PcGames.pause(j) })
            if (j.stage != Stage.Done && j.stage != Stage.Running && jobs.count { it.stage != Stage.Done } > 1) add(MenuAction("first", Tx.s(R.string.shop_first), Glyph.Star, Palette.Sky) { close(); PcGames.first(j) })
            if (j.stage != Stage.Done) add(MenuAction("cancel", Tx.s(R.string.shop_cancel_get), Glyph.Trash, Palette.Peach) { close(); PcGames.cancel(j) })
        }
        MenuSpec("downloadmenu:${j.id}", j.title, ShopWords.stage(j), SystemColors.of(j.system), actions, null) { gameOf(j)?.let { GameArt(it, told = true) } }
    }
}

/** What A does on a download: always the one thing that helps now. */
private class Step(val label: String, val glyph: Glyph, val color: Color, val run: () -> Unit)

/** What sets right why [j] stopped; null when trying again is all there is. */
private fun fix(ctx: android.content.Context, j: Job): Step? = when (j.trouble) {
    Trouble.Denied -> Step(Tx.s(R.string.shop_fix_connect), Glyph.Swap, Palette.Mint) { ShopConnect.reopen() }
    Trouble.NoFolder -> Step(Tx.s(R.string.shop_fix_place), Glyph.Folder, Palette.Mint) {
        FocusMemory.remember(Route.SettingsPage(ShopUi.SETTINGS).key, rowKey("PC games", "Save games to"))
        ShopUi.settings()
    }
    Trouble.NoRoom -> Step(Tx.s(R.string.shop_fix_room), Glyph.Trash, Palette.Mint) { SystemUi.open(SystemUi.STORAGE) }
    // Files shows Tandem's own ROMs folder; one of that name elsewhere is named in the row.
    Trouble.Exists -> j.parts.firstOrNull()?.let { File(j.folder, it.to) }?.takeIf { it.path.startsWith(Library.romsDir.path + "/") }?.let { f ->
        Step(Tx.s(R.string.shop_fix_files), Glyph.FolderOpen, Palette.Mint) { showInFiles(f) }
    }
    // Asking for the same .zip again only gets the same .zip.
    Trouble.BadZip -> Step(Tx.s(R.string.shop_cancel_get), Glyph.Trash, Palette.Peach) { PcGames.cancel(j) }
    else -> null
}

private fun showInFiles(f: File) {
    FilesState.stack.clear()
    var dir = Library.romsDir
    for (p in f.path.removePrefix(dir.path + "/").split('/').dropLast(1)) { dir = File(dir, p); FilesState.stack.add(dir) }
    FocusMemory.remember("${Route.Tool("files").key}:${dir.path}", f.path)
    Nav.go(Route.Tool("files"))
}

private fun step(ctx: android.content.Context, j: Job, g: Game?): Step? = when {
    PcGames.renewing == j.id -> null
    j.stage == Stage.Done -> if (j.id in PcGames.landing) null else Step(Tx.s(R.string.menus_game_play), Glyph.Play, Palette.Mint) { g?.let { ShopGet.press(ctx, it) } }
    j.stage == Stage.Paused -> Step(Tx.s(R.string.shop_resume), Glyph.Play, Palette.Mint) { PcGames.resume(j) }
    j.stage == Stage.Failed -> fix(ctx, j) ?: Step(Tx.s(R.string.shop_try_again), Glyph.Refresh, Palette.Mint) { PcGames.retry(j) }
    PcGames.reach == Reach.Private -> Step(Tx.s(R.string.shop_fix_private), Glyph.Shield, Palette.Mint) { PrivateMode.turnOff() }
    PcGames.waits(j) == Waits.Pc || PcGames.waits(j) == Waits.Files -> Step(Tx.s(R.string.shop_try_again), Glyph.Refresh, Palette.Mint) { PcGames.nudge() }
    else -> Step(Tx.s(R.string.shop_pause), Glyph.Pause, Palette.Butter) { PcGames.pause(j) }
}

/** The highlighted download on the other screen: its name, where it stands, why it doesn't move, and A. */
private fun show(ctx: android.content.Context, j: Job, g: Game?) {
    val color = when (j.stage) { Stage.Failed -> Palette.Peach; Stage.Done -> Palette.Mint; else -> Palette.Accent }
    if (j.stage == Stage.Done && j.id !in PcGames.landing && g != null) Selection.current = Selected.GameItem(PcGames.here(g) ?: g)
    else Selection.current = Selected.Setting(
        j.title, if (j.stage == Stage.Running && !ShopWords.held(j)) Tx.s(R.string.shop_downloads) else ShopWords.stage(j), ShopWords.why(j) ?: g?.platform?.name, color,
        step(ctx, j, g)?.label.orEmpty(),
    )
}

@Composable
private fun DownloadRow(j: Job, g: Game?, modifier: Modifier, lit: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val color = when { j.stage == Stage.Failed -> Palette.Peach; j.stage == Stage.Done -> Palette.Mint; j.stage == Stage.Paused || ShopWords.held(j) -> Palette.Butter; j.stage == Stage.Waiting -> Palette.Muted; else -> Palette.Accent }
    FocusCard(modifier.fillMaxWidth().height(82.dp), glow = SystemColors.of(j.system), shape = RoundedCornerShape(18.dp), onFocus = onFocus, entry = true, onClick = onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(0.8f), contentAlignment = Alignment.Center) {
                // Too small for a name: without a cover, its system's own icon.
                val system = g?.platform ?: Libraries.byId(j.system)?.platform
                if (g != null && Libraries.of(g)?.box(g) != null) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp))) { GameCover(g, fill = true, told = true) }
                else if (system != null) SystemIcon(system, 50.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(j.title, style = MaterialTheme.typography.titleMedium.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val got = PcGames.gotOf(j)
                val why = ShopWords.why(j)
                if (j.stage == Stage.Failed || ShopWords.held(j)) Text(why.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
                else PartsText(
                    run {
                        val size = if (j.stage == Stage.Done || got == 0L) ShopWords.size(j.bytes) else Tx.s(R.string.shop_of, ShopWords.size(got), ShopWords.size(j.bytes))
                        listOfNotNull(size, if (j.stage == Stage.Running) ShopWords.pace() else why, g?.platform?.name).joinParts()
                    },
                    MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                )
                // One not begun yet has nothing to fill.
                if (j.stage == Stage.Running || (got > 0 && j.stage != Stage.Done)) Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(color.copy(alpha = 0.2f), cornerRadius = r)
                    val w = size.width * PcGames.progressOf(j)
                    if (w > 0) drawRoundRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(ShopWords.stage(j), style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
                // On the row itself what A does: nobody has to look for the way on.
                if (lit) step(ctx, j, g)?.let { ButtonHint("A", it.label, it.color, tappable = false) }
            }
        }
    }
}
