package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.AndroidApps
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.LiftFrom
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.SecondaryHome
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.AppPrefs
import io.github.zahakj.tandem.data.AppShelf
import io.github.zahakj.tandem.data.AppShelves
import io.github.zahakj.tandem.data.AppUse
import io.github.zahakj.tandem.data.AppsOpened
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.ShelfApp
import io.github.zahakj.tandem.data.ShelfKind
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * All apps, as a place of the console: it stands where the home's tiles were, on the home's own background, in the
 * home's tiles and under its highlight. The highlighted app has the other screen (AppDetails.kt); with one screen, a
 * part of this one. The player's apps come in shelves (data/AppShelves.kt), search is on X.
 */

const val APPS_GRID_TAG = "apps-grid"

/** Not apps, but among them at the very end: Android's own Home, and the apps the player hid. */
private const val STOCK_HOME = "apps:home"
private const val HIDDEN = "apps:hidden"

/** What Android says of the apps, read off the main thread and kept, so the place opens with them there. */
object AppsRead {
    @Volatile private var last: List<ShelfApp>? = null
    val cached: List<ShelfApp>? get() = last

    /** Blocking. */
    fun load(ctx: Context): List<ShelfApp> {
        val pm = ctx.packageManager
        val browsers = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER), 0).map { it.activityInfo.packageName }.toSet()
        }.getOrDefault(emptySet())
        return Dock.allApps(ctx).map { a ->
            val info = runCatching { pm.getApplicationInfo(a.pkg, 0) }.getOrNull()
            val use = when {
                a.pkg in browsers || info?.category == ApplicationInfo.CATEGORY_SOCIAL -> AppUse.Web
                info?.category == ApplicationInfo.CATEGORY_VIDEO || info?.category == ApplicationInfo.CATEGORY_AUDIO -> AppUse.Media
                else -> AppUse.Other
            }
            val came = info != null && info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            ShelfApp(a.pkg, a.label, use, system = came && use == AppUse.Other, emulator = AndroidApps.isEmulator(a.pkg))
        }.also { last = it }
    }
}

internal fun shelfName(k: ShelfKind): String = when (k) {
    ShelfKind.All -> ""
    ShelfKind.Pinned -> Tx.s(R.string.appsplace_shelf_pinned)
    ShelfKind.Lately -> Tx.s(R.string.appsplace_shelf_lately)
    ShelfKind.Media -> Tx.s(R.string.appsplace_shelf_media)
    ShelfKind.Web -> Tx.s(R.string.appsplace_shelf_web)
    ShelfKind.More -> Tx.s(R.string.appsplace_shelf_more)
    ShelfKind.Emulators -> Tx.s(R.string.appsplace_shelf_emulators)
    ShelfKind.System -> Tx.s(R.string.appsplace_shelf_system)
}

/** One shelf as it is laid out: its name ("" for none) and its tiles. */
private class AppsRow(val key: String, val name: String, val tiles: List<GridItem>)

@Composable
fun AppsPlace() {
    val ctx = LocalContext.current
    // Read before it is asked for, so no opening waits for the package manager.
    val changes = Emulators.changes
    LaunchedEffect(changes) {
        AppsOpened.init(ctx)
        // The home comes first: nobody is in here in its first seconds.
        kotlinx.coroutines.delay(3000)
        withContext(Dispatchers.IO) { AppsRead.load(ctx) }
    }
    LaunchedEffect(Panels.apps) { if (Panels.apps) { AppsDrawerState.query = ""; AppsDrawerState.showHidden = false } }
    OverlayPanel(Panels.apps, onClose = { if (AppsDrawerState.query.isNotEmpty()) AppsDrawerState.query = "" else Panels.close() }, blursBehindMenus = true, place = true) { AppsPage() }
}

@Composable
private fun AppsPage() {
    val ctx = LocalContext.current
    val prefs = AppPrefs.data
    // Read again when one was installed or removed meanwhile, in a store opened from here.
    val changes = Emulators.changes
    val apps by produceState(AppsRead.cached, prefs, changes) { value = withContext(Dispatchers.IO) { AppsRead.load(ctx) } }
    val dock = remember(HomeStore.settings.dock) { Dock.pinned(ctx).filter { Dock.builtIn(it) == null } }
    val query = AppsDrawerState.query
    val showHidden = AppsDrawerState.showHidden
    val hidden = remember(prefs) { prefs.apps.filterValues { it.hidden }.keys }
    // As it was when the place opened: an app doesn't change its shelf while the player is on it.
    val opened = remember { AppsOpened.at }
    val home = remember { SecondaryHome.stockHome(ctx) != null }
    val list = apps ?: return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alone = ScreenRoles.alone
        val beside = alone && maxWidth > maxHeight * 1.5f
        val strip = maxHeight * 0.3f
        val fit = AppsFit.of(if (beside) maxWidth * (1f - BesideShare) else maxWidth, if (alone && !beside) maxHeight - strip else maxHeight, Store.settings.look.gridGap)
        val rows = remember(list, dock, query, showHidden, hidden, opened, fit.cols, io.github.zahakj.tandem.Lang.revision.intValue) {
            val all = list.map { it.copy(opened = opened[it.pkg] ?: 0) }
            val out = if (showHidden) emptySet() else hidden
            val shelves = if (query.isEmpty()) AppShelves.of(all, dock, out, fit.cols) else listOf(AppShelf(ShelfKind.All, AppShelves.search(all, query, out))).filter { it.apps.isNotEmpty() }
            val rows = shelves.map { s -> AppsRow(s.kind.name, shelfName(s.kind), s.apps.map { tileOf(ctx, it, hidden = it.pkg in hidden) }) }
            val show = toolTile(HIDDEN, Tx.s(if (showHidden) R.string.appsplace_hide_hidden else R.string.home_apps_show_hidden), if (showHidden) Glyph.Eye else Glyph.EyeOff)
            // Nothing found but one the player hid: the way to it stands there.
            if (query.isNotEmpty()) return@remember if (rows.isEmpty() && AppShelves.search(all, query, emptySet()).isNotEmpty()) listOf(AppsRow(HIDDEN, "", listOf(show))) else rows
            val last = listOfNotNull(
                show.takeIf { list.any { a -> a.pkg in hidden } },
                toolTile(STOCK_HOME, Tx.s(R.string.appsplace_android_home), Glyph.Home).takeIf { home },
            )
            if (last.isEmpty()) rows
            else if (rows.lastOrNull()?.key == ShelfKind.System.name) rows.dropLast(1) + rows.last().let { AppsRow(it.key, it.name, it.tiles + last) }
            else rows + AppsRow(ShelfKind.System.name, shelfName(ShelfKind.System), last)
        }
        if (beside) Row(Modifier.fillMaxSize()) {
            AppStage(Modifier.fillMaxHeight().fillMaxWidth(BesideShare), small = false)
            Shelves(rows, fit, query, Modifier.weight(1f).fillMaxHeight())
        } else if (alone) Column(Modifier.fillMaxSize()) {
            AppStage(Modifier.fillMaxWidth().height(strip), small = true)
            Shelves(rows, fit, query, Modifier.weight(1f).fillMaxWidth())
        } else Shelves(rows, fit, query, Modifier.fillMaxSize())
    }
}

/** What the highlighted app has of a wide screen that is the only one. */
private const val BesideShare = 0.34f

/** How the tiles stand: as many across as fit, as far apart as the home's own. */
internal class AppsFit(val cols: Int, val tile: Dp, val gap: Dp) {
    companion object {
        val Side = 26.dp

        fun of(w: Dp, h: Dp, gapShare: Float): AppsFit {
            val want: Dp = if (h < 400.dp) 80.dp else 104.dp
            val wide = w - Side * 2
            val share = gapShare.coerceIn(0.16f, 0.34f)
            val cols = ((wide + want * share) / (want * (1 + share))).toInt().coerceIn(3, 9)
            val tile = wide / (cols + (cols - 1) * share)
            return AppsFit(cols, tile, tile * share)
        }
    }
}

/**
 * The room to leave under the last row, in px, so that the shelves come to rest on whole rows at their end too. [rows]: how
 * many rows each shelf has, and whether its name stands over them.
 */
internal fun restRoom(rows: List<Pair<Int, Boolean>>, top: Int, name: Int, row: Int, view: Int): Int {
    val at = ArrayList<Int>()
    var y = top
    for ((n, named) in rows) { if (named) y += name; repeat(n) { at += y - top; y += row } }
    val far = y - view
    return if (far <= 0) 0 else (at.firstOrNull { it >= far } ?: far) - far
}

private fun tileOf(ctx: Context, a: ShelfApp, hidden: Boolean) = GridItem(
    a.pkg, TileKind.App, a.label, "", "", appTint(a.pkg), TileArt.App(a.pkg), emptyList(), Selected.App(a.pkg),
    default = false, open = {}, pkg = a.pkg, hidden = hidden,
)

private fun toolTile(key: String, title: String, glyph: Glyph) = GridItem(
    key, TileKind.BuiltIn, title, "", "", AppStageTone.Calm, TileArt.Symbol(glyph, AppStageTone.Calm), emptyList(),
    Selected.Group(title, "", emptyList(), AppStageTone.Calm), default = false, open = {},
)

/** Its tiles are on their way out of the button that opened it, or back ([outOfTheDock]). */
private fun HomeAway.flying() = (into?.invoke() ?: 1f) < 1f

/** The highlighted row always comes to rest in one place, right under its shelf's name: only the tiles move past it, a whole row at a time. */
@OptIn(ExperimentalFoundationApi::class)
private class ShelfInView(private val top: Float, private val grid: LazyGridState, private val away: HomeAway) : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = spring(stiffness = 700f)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // A tile in flight isn't where it will stand: the row is set once they have landed.
        if (away.flying()) return 0f
        val by = offset - top
        return if (kotlin.math.abs(by) < 1f || by > 0f && !grid.canScrollForward || by < 0f && !grid.canScrollBackward) 0f else by
    }
}

private val NameRoom = 40.dp

/** From a shelf's name to its tiles, clear of the highlight's ring; the same over the grid and in it. */
private val RowTop = 22.dp

/** Under a row: its highlight's ring, the lit tile's name, and room to breathe. */
private val RowFoot = 42.dp

/** A name's own height in the grid: as far from its tiles as the one over the grid from the first. */
private val NameHigh = 46.dp

/** The shelf the first row in view belongs to: its name stands over the grid, so the highlighted row always has it. "" while that name is still in the grid itself. */
private fun LazyGridState.shelfAtTop(shelfOf: Map<String, String>, past: Float): String? =
    layoutInfo.visibleItemsInfo.firstOrNull { it.offset.y + it.size.height - layoutInfo.viewportStartOffset > past }?.let { shelfOf[it.key] }

/** One press of the D-pad among the shelves: [along] them or from line to line, [on] or back. */
private enum class ShelfStep(val along: Boolean, val on: Boolean) { Before(true, false), After(true, true), Up(false, false), Down(false, true) }

/** A line up or down from the tile at [at], in its own column or the last one a shorter line has; null past either end. [sizes]: the tiles of each shelf. */
internal fun lineStep(sizes: List<Int>, cols: Int, at: Int, down: Boolean): Int? {
    var start = 0
    val lines = ArrayList<IntRange>()
    for (n in sizes) { for (i in 0 until n step cols) lines += start + i until start + minOf(i + cols, n); start += n }
    val line = lines.indexOfFirst { at in it }
    if (line < 0) return null
    val to = lines.getOrNull(if (down) line + 1 else line - 1) ?: return null
    return minOf(to.first + (at - lines[line].first), to.last)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Shelves(rows: List<AppsRow>, fit: AppsFit, query: String, modifier: Modifier) = Column(modifier) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val alone = ScreenRoles.alone
    // As tall as the names really are, in their language and at Android's text size: what they need past the usual 20 dp is
    // room they get, over the shelf and under the lit app.
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val shelfStyle = LocalTextStyle.current.merge(MaterialTheme.typography.titleSmall)
    val litStyle = LocalTextStyle.current.merge(MaterialTheme.typography.labelLarge)
    val larger = remember(rows, shelfStyle, litStyle, density) {
        val tallest = maxOf(rows.maxOfOrNull { measurer.measure(it.name, shelfStyle, maxLines = 1).size.height } ?: 0, measurer.measure("", litStyle, maxLines = 1).size.height)
        // One pixel more: the row's height and the room under the name are each rounded.
        with(density) { (tallest + 1).toDp() - 20.dp }.coerceAtLeast(0.dp)
    }
    val high = NameHigh + larger
    val foot = RowFoot + larger
    if (query.isNotEmpty()) Text(
        if (rows.none { s -> s.tiles.any { it.pkg != null } }) Tx.s(R.string.home_apps_no_match, query) else query, Modifier.padding(start = 26.dp, end = 26.dp, top = 18.dp),
        style = MaterialTheme.typography.titleLarge, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    // Android's Home and the hidden ones have no menu; the first highlighted is an app.
    var tool by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val grid = rememberLazyGridState()
    val named = !rows.firstOrNull()?.name.isNullOrEmpty()
    if (named) {
        val shelfOf = remember(rows) { rows.flatMap { s -> s.tiles.map { it.key to s.name } + ("name:${s.key}" to "") }.toMap() }
        val past = with(density) { (RowTop + 12.dp).toPx() }
        val top by remember(rows) { derivedStateOf { grid.shelfAtTop(shelfOf, past) ?: rows.first().name } }
        Crossfade(top, Modifier.padding(start = AppsFit.Side, end = AppsFit.Side, top = if (alone) 0.dp else 12.dp), Motion.timed(140), label = "shelf") { ShelfTitle(it, NameRoom + larger, 4.dp) }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val tile = fit.tile
        val cols = fit.cols
        val corner = tile * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f)
        // Under every tile, under the highlighted one, or nowhere, as on the home (Icon names).
        val names = Titles.prefs().iconNames
        val order = remember(rows) { rows.flatMap { it.tiles }.map { it.key } }
        val asks = remember(order) { order.associateWith { FocusRequester() } }
        val places = remember { HashMap<String, LayoutCoordinates>() }
        val lit = remember { mutableStateOf<String?>(null) }
        val ring = rememberTravelRing()
        val away = HomeAway.here
        ring?.along = { away.into?.invoke() }
        val soft = tile * 0.6f
        val edge = rememberEdgeFade(grid, length = soft)
        // Nothing is ever cut at the upper edge at rest; at the lower one the next row dissolves.
        val fade = remember(edge) { EdgeFade(false, soft, 10.dp, edge.start, edge.end) }
        val top = if (named || query.isNotEmpty()) RowTop else foot
        val spec = remember(density, top, grid, away) { ShelfInView(with(density) { top.toPx() }, grid, away) }
        val edges = remember(density, fade) { RingEdges(false, with(density) { fade.length.toPx() }, { 0f }, { fade.end() }) }
        val rest = remember(rows, cols, tile, maxHeight, density, top, high, foot) {
            with(density) {
                restRoom(rows.mapIndexed { i, s -> (s.tiles.size + cols - 1) / cols to (s.name.isNotEmpty() && !(named && i == 0)) }, top.roundToPx(), high.roundToPx(), (tile + foot).roundToPx(), maxHeight.roundToPx()).toDp()
            }
        }
        LaunchedEffect(query) { if (query.isNotEmpty()) grid.scrollToItem(0) }
        LaunchedEffect(grid, away) {
            androidx.compose.runtime.snapshotFlow { away.flying() }.collect { if (!it) grid.layoutInfo.visibleItemsInfo.firstOrNull { i -> i.key == FocusMemory.get("apps") }?.let { i -> if (i.offset.y != 0) grid.animateScrollBy(i.offset.y.toFloat()) } }
        }
        // An app that came before the first one while the place stood at its beginning: still at its beginning.
        LaunchedEffect(order) { if (grid.firstVisibleItemIndex <= cols) grid.requestScrollToItem(0) }
        // Up and Down by the column, not by what the focus search meets first: over a shelf's name the line above isn't
        // laid out yet, and the search took its last app. Left and Right go along the shelves: past a line's end is the next app.
        val sizes = remember(rows) { rows.map { it.tiles.size } }
        val shelfAt = remember(rows) { rows.flatMap { s -> s.tiles.map { s.key } } }
        // Where each tile stands in the grid, which counts the names between the shelves too.
        val slotAt = remember(rows) { var names = 0; var n = 0; rows.flatMap { s -> if (s.name.isNotEmpty() && !(named && s === rows.first())) names++; s.tiles.map { n++ + names } } }
        val bringing = remember { booleanArrayOf(false) }
        // Presses that came while a line was brought in, at most three: letting go stops a held one almost at once.
        val waiting = remember { ArrayDeque<ShelfStep>() }
        fun step(first: ShelfStep): Boolean {
            if (bringing[0]) {
                if (waiting.lastOrNull()?.let { it != first && it.along == first.along } == true) waiting.clear()
                if (waiting.size < 3) waiting += first
                return true
            }
            fun lit() = order.indexOf(FocusMemory.get("apps"))
            fun next(s: ShelfStep) = lit().let { at -> if (at < 0) null else if (s.along) (at + if (s.on) 1 else -1).takeIf { it in order.indices } else lineStep(sizes, cols, at, s.on) }
            fun place(i: Int) = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == order.getOrNull(i) }
            // Past the first line and the last one Up and Down are the focus search's, as ever; along the shelves there is nothing more.
            val to = next(first) ?: return first.along
            if (place(to) != null) { asks[order[to]]?.let { runCatching { it.requestFocus() } }; return true }
            bringing[0] = true
            scope.launch {
                try {
                    var at: Int? = to
                    while (true) {
                        if (at != null) {
                            val from = lit()
                            val now = place(from)
                            // A finger left the highlight behind, out of view: straight to the line.
                            if (place(at) == null) if (now == null) grid.scrollToItem(slotAt[at]) else {
                                val line = with(density) { (tile + foot).toPx() + if (shelfAt[from] != shelfAt[at]) high.toPx() else 0f }
                                grid.animateScrollBy(now.offset.y + if (at > from) line else -line, tween(90))
                            }
                            asks[order[at]]?.let { runCatching { it.requestFocus() } }
                        }
                        at = next(waiting.removeFirstOrNull() ?: break)
                    }
                } finally { bringing[0] = false; waiting.clear() }
            }
            return true
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyVerticalGrid(
                GridCells.Fixed(cols),
                Modifier.fillMaxSize().testTag(APPS_GRID_TAG)
                    .onPreviewKeyEvent { e ->
                        val s = when (e.key) {
                            Key.DirectionRight -> if (rtlNow) ShelfStep.Before else ShelfStep.After
                            Key.DirectionLeft -> if (rtlNow) ShelfStep.After else ShelfStep.Before
                            Key.DirectionDown -> ShelfStep.Down
                            Key.DirectionUp -> ShelfStep.Up
                            else -> return@onPreviewKeyEvent false
                        }
                        e.type == KeyEventType.KeyDown && step(s)
                    }
                    .fadingEdges(fade).lazyDpad(grid),
                state = grid,
                contentPadding = PaddingValues(start = AppsFit.Side, end = AppsFit.Side, top = top, bottom = rest),
                horizontalArrangement = Arrangement.spacedBy(fit.gap),
            ) {
                for (s in rows) {
                    if (s.name.isNotEmpty() && !(named && s === rows.first())) item("name:${s.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "name") {
                        ShelfTitle(s.name, high, RowTop + 4.dp)
                    }
                    items(s.tiles, key = { it.key }, contentType = { "app" }) { t ->
                        Box(Modifier.height(tile + foot).outOfTheDock(away), contentAlignment = Alignment.TopCenter) {
                            IconTile(
                                t, tile, corner, TitleSpot.IconGridHome, travel = ring,
                                modifier = Modifier.onGloballyPositioned { places[t.key] = it }
                                    .onFocusChanged {
                                        if (it.hasFocus) lit.value = t.key else { if (lit.value == t.key) lit.value = null; if (Panels.focusedApp == t.pkg) Panels.focusedApp = null }
                                    }
                                    .focusRequester(asks.getValue(t.key))
                                    .remembersFocus("apps", t.key, t.key == order.first(), known = { it in asks }),
                                onFocus = {
                                    FocusMemory.remember("apps", t.key)
                                    Panels.focusedApp = t.pkg
                                    tool = t.pkg == null
                                    Selection.follow(later = true, pass = t::passing) { IconGrid.spot = t.takeIf { it.pkg == null }; Selection.current = t.selected }
                                },
                                onClick = { open(ctx, t, places[t.key]?.takeIf { it.isAttached }?.let { c -> LiftFrom(view, c.boundsInWindow().let { b -> android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) }) }) },
                            )
                            if (names == Titles.FOCUS) LitName(t.title, Modifier.padding(top = tile + 14.dp).wrapContentWidth(unbounded = true).widthIn(max = tile + fit.gap * 1.7f)) { lit.value == t.key }
                        }
                    }
                }
            }
        }
        if (ring != null) Box(Modifier.matchParentSize().travelOverlay(ring, with(density) { 3.5.dp.toPx() }, edges) { false })
    }
    HintRow(4.dp, Modifier.align(Alignment.End).padding(end = 20.dp, bottom = 10.dp)) {
        ButtonHint("A", Tx.s(R.string.library_app_hint_open), Palette.Mint)
        if (!tool) ButtonHint("Y", Tx.s(R.string.library_app_hint_options), Palette.Butter, glyph = Glyph.Menu)
        ButtonHint("X", Tx.s(R.string.home_apps_hint_search), Palette.Sky, glyph = Glyph.Search)
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
    }
}

@Composable
private fun ShelfTitle(name: String, high: Dp, foot: Dp) = Box(Modifier.height(high).padding(bottom = foot), contentAlignment = Alignment.BottomStart) {
    Text(name, style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The highlighted app's name under its tile, clear of the ring. [on] is read here alone, so a move wakes two names and no tile. */
@Composable
private fun LitName(name: String, modifier: Modifier, on: () -> Boolean) {
    val lit by remember { derivedStateOf(on) }
    val shown = animateFloatAsState(if (lit) 1f else 0f, Motion.timed(if (lit) 140 else 70), label = "app-name")
    val here by remember { derivedStateOf { shown.value > 0f } }
    if (lit || here) Text(name, modifier.graphicsLayer { alpha = shown.value }, style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** As the place comes, its tiles spread out of the button that opened it, the nearest first; as it goes, they gather there again. */
private fun Modifier.outOfTheDock(away: HomeAway): Modifier {
    val at = arrayOfNulls<LayoutCoordinates>(1)
    return onGloballyPositioned { at[0] = it }.graphicsLayer {
        val p = away.into?.invoke() ?: 1f
        val from = HomeAway.from
        if (p >= 1f || Motion.still) return@graphicsLayer
        val c = at[0]?.takeIf { it.isAttached }
        val way = if (from == null || c == null) Offset.Zero else from - c.localToWindow(Offset(size.width / 2f, size.height / 2f))
        val q = spread(p, way.getDistance() / (900.dp.toPx()))
        translationX = way.x * 0.5f * (1f - q); translationY = way.y * 0.5f * (1f - q)
        scaleX = 0.6f + 0.4f * q; scaleY = scaleX
    }
}

/** How far a tile [far] (0 near, 1 a screen away) from where the place comes from has got at [p]: later, but there with the others at 1. */
internal fun spread(p: Float, far: Float): Float {
    val late = 0.3f * far.coerceIn(0f, 1f)
    return FastOutSlowInEasing.transform(((p - late) / (1f - late)).coerceIn(0f, 1f))
}

/** An app opens out of its tile and the place stays as it is behind it, so coming back is coming back to that tile. */
private fun open(ctx: Context, t: GridItem, from: LiftFrom?) {
    when (t.key) {
        HIDDEN -> AppsDrawerState.showHidden = !AppsDrawerState.showHidden
        STOCK_HOME -> { Panels.close(); if (!SecondaryHome.openStockHome(ctx)) Toasts.show(Tx.s(R.string.home_apps_stock_home_failed)) }
        else -> {
            val pkg = t.pkg ?: return
            // A game goes through the games' own launch, which wants the screen to itself.
            if (AppActions.isGame(pkg)) Panels.close()
            Dock.open(ctx, pkg, from = from)
        }
    }
}
