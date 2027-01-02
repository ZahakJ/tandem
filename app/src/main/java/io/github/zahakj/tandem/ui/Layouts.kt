package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.RowSpec
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.setup.quietInSetup
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import java.io.File
import kotlin.math.abs

/** Home layouts offered in Appearance (a getter: the names are in the language of the moment). */
val HomeLayouts: List<Pair<String, String>>
    get() = listOf(
        "shelves" to Tx.s(R.string.home_layout_shelves),
        "grid" to Tx.s(R.string.home_layout_grid),
        "carousel" to Tx.s(R.string.home_layout_carousel),
        "list" to Tx.s(R.string.home_layout_list),
        "console" to Tx.s(R.string.home_layout_console),
        "orbit" to Tx.s(R.string.home_layout_orbit),
        "spotlight" to Tx.s(R.string.home_layout_spotlight),
        "stage" to Tx.s(R.string.home_layout_stage),
        "prism" to Tx.s(R.string.home_layout_prism),
    )

/** How games show inside a system or collection. */
val GameViews: List<Pair<String, String>>
    get() = listOf(
        "grid" to Tx.s(R.string.home_view_grid), "list" to Tx.s(R.string.home_view_list), "carousel" to Tx.s(R.string.home_view_carousel),
        "shelf" to Tx.s(R.string.home_view_shelf), "case" to Tx.s(R.string.home_view_case),
    ) + if (Store.settings.look.homeLayout == "console") listOf("world" to Tx.s(R.string.home_view_world)) else emptyList()

/** The games view after [v], for the view button over a system or collection. */
fun nextGameView(v: String): String = GameViews[(GameViews.indexOfFirst { it.first == v } + 1).mod(GameViews.size)].first

// --- Folders as popups ------------------------------------------------------------------------------------

/** A folder or collection shown as a popup over the current screen; folders opened inside it stack, B goes back one. */
object FolderPopup {
    private var shown by mutableStateOf<Route?>(null)
    var route: Route?
        get() = shown
        private set(value) { if ((value != null) != (shown != null)) io.github.zahakj.tandem.Selection.popup("folder", value != null); shown = value }
    /** [route] once something in it is highlighted: until then the other screen shows the page's own, with the page's own buttons. */
    val said: Route? get() = shown.takeUnless { io.github.zahakj.tandem.Selection.popupUnsaid }
    private val parents = ArrayList<Route>()
    /** The folders B goes back through, and the one on show last; none while the panel is closed. */
    internal val trail: List<Route> get() = parents + listOfNotNull(route)
    /** The page it was opened again over ([openAgain]), as that page comes back. */
    private var again: Route? = null

    /** The folders a place (Journal, Achievements…) opened over, and the page they were on. */
    private class Under(val page: Route, val folders: List<Route>, val tile: String?)
    private var under: Under? = null

    /** A place opens: the folders go, and [comeBack] has them again as it closes. */
    fun stepAside() {
        val was = Under(Nav.route, parents + listOfNotNull(route), IconGrid.openFolder).takeIf { it.folders.isNotEmpty() || it.tile != null }
        if (route != null) close()
        IconGrid.openFolder = null
        under = was
    }

    fun comeBack() {
        val u = under ?: return
        under = null
        if (Nav.route != u.page || route != null || IconGrid.openFolder != null) return
        IconGrid.openFolder = u.tile
        u.folders.forEach(::open)
    }

    fun open(r: Route) {
        route?.let { if (it != r) parents.add(it) }
        route = r
    }

    /** [folders], one in the other, over the page that comes back with them: its coming doesn't close them. */
    internal fun openAgain(folders: List<Route>) {
        if (folders.isEmpty()) return
        again = Nav.route
        folders.forEach(::open)
    }

    /** Another page shows: closed, unless it came back with that page. */
    internal fun pageTurned() { if (route != null && again != Nav.route) close() }

    /** B or the back button: the folder it was opened from, or closed. */
    fun back() {
        route = parents.removeLastOrNull()
        if (route == null) handBack()
    }

    fun close() {
        parents.clear()
        under = null
        again = null
        route = null
        handBack()
    }

    /**
     * The highlight goes back to the tile the folder was opened from. With Reduce motion the folder is gone at once, before the
     * tile has asked: Android then gave the focus to the first thing on the page, and the next A was for the last game played.
     */
    private fun handBack() {
        val page = Nav.route.key
        FocusMemory.get(page)?.let { FocusMemory.promise(page, it, goes = true, here = { Nav.route.key == page && PageFocus.has(page, it) }) }
        Nav.focusTick++
    }
}

/** Opens a folder or collection: as a page, or as a popup when the user prefers that (the icon grid does by default). */
fun openFolder(route: Route) {
    val look = Store.settings.look
    // On the icon grid, from its home, both Folders open styles use the folder panel (FolderOpen: edge to edge for
    // Full page), as a system arranged as a folder does; Home & layout › Open folders never overrides it.
    val onGrid = look.homeLayout == "grid"
    val iconGridPopup = onGrid && (Nav.route == Route.Home || FolderPopup.route != null)
    val canPop = route is Route.System || route is Route.Collection || (iconGridPopup && route == Route.Genres)
    val pops = if (onGrid) iconGridPopup else FolderOpen.style() == FolderOpen.POPUP
    if (pops && canPop) FolderPopup.open(route) else Nav.go(route)
}

/** The folder popup. Composed in the app root, under the game menu so Y still works inside it. */
@Composable
fun FolderPopupHost() {
    // Going to another page (Start for settings, say) closes the popup.
    androidx.compose.runtime.LaunchedEffect(Nav.route) { FolderPopup.pageTurned() }
    // So do Play next, Journal and Achievements, which are no page: left open under them, a folder took B for itself.
    // It is open again when they close.
    val placed = Places.open
    androidx.compose.runtime.LaunchedEffect(placed) { if (placed) FolderPopup.stepAside() else FolderPopup.comeBack() }
    // Make it yours shows an option inside a folder: the same panel, with nothing opened (StudioPlace).
    val current = FolderPopup.route ?: StudioPlace.popup()
    val close = { if (FolderPopup.route != null) FolderPopup.back() else if (Studio.open) Studio.tapB() }
    val shown = rememberLatest(current)
    // Opened from a tile on the icon grid: the popup grows out of that tile and shrinks back into it.
    val morph = rememberMorph(current != null) {
        val r = current ?: return@rememberMorph null
        val key = (SmartFolders.tileKey(r) ?: homeTileKey(r))?.takeIf { it == IconGrid.openedFrom && IconGrid.enabled }
        val item = key?.let { IconGrid.menuData?.first?.item(it) }
        item?.let { tileMorph(key, it.art, it.color) }
    }
    // A folder of games you come back to, like the same folder opened as a page: it keeps its highlight.
    val full = FolderOpen.fullscreen
    OverlayPanel(current != null, onClose = close, morph = morph, blursBehindMenus = true, fullscreen = full, withDetails = true) {
        val r = shown ?: return@OverlayPanel
        val (title, color) = when (r) {
            is Route.System -> listOfNotNull(Libraries.byId(r.platformId)?.platform?.name, r.folder).joinToString("  ›  ") to SystemColors.of(r.platformId)
            is Route.Collection -> (Collections.byId(r.id)?.title.orEmpty()) to (Collections.byId(r.id)?.color ?: Palette.Lavender)
            Route.Genres -> Tx.s(R.string.home_genres) to Palette.Sky
            else -> "" to Palette.Lavender
        }
        val look = Store.settings.look
        val header = rememberHeaderFocus()
        val smart = SmartFolders.folderOf(r)
        // This week's board has no sort or view: its week takes their place, its buttons are said with the game's,
        // and the board below gets the whole height.
        val week = r is Route.Collection && r.id == io.github.zahakj.tandem.ThisWeek.ID && io.github.zahakj.tandem.ThisWeek.enabled
        FolderSheet(title, if (week) weekOfText() else null, color, onBack = close, art = SmartFolders.art(r) ?: folderArtFor(r), header = if (week) null else header, fullscreen = full, actions = {
            // Sort and view, reachable with Up from the first row (or a tap): Up lands on the one above (Focus.kt).
            // A smart folder keeps its own sort (Y › Edit rules…).
            if (!week && r != Route.Genres) {
                if (smart == null) FocusCard(
                    Modifier.height(36.dp).headerControl(header, "sort"), glow = Palette.Sky, shape = ButtonShape,
                    onClick = { Store.updateSettings { it.copy(sort = io.github.zahakj.tandem.data.SortOrder.entries[(it.sort.ordinal + 1) % io.github.zahakj.tandem.data.SortOrder.entries.size]) } },
                ) {
                    Row(Modifier.padding(horizontal = 12.dp).align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Sort, Palette.Text, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(Store.settings.sort.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                if (smart == null) Spacer(Modifier.width(8.dp))
                FocusCard(
                    Modifier.height(36.dp).headerControl(header, "view"), glow = Palette.Sky, shape = ButtonShape,
                    onClick = { Store.updateSettings { it.copy(look = it.look.withView(nextGameView(it.look.openView))) } },
                ) {
                    Row(Modifier.padding(horizontal = 12.dp).align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(if (look.openView == "list") Glyph.Sort else Glyph.Grid, Palette.Text, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(GameViews.firstOrNull { it.first == look.openView }?.second ?: Tx.s(R.string.home_view_grid), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }) {
            when (r) {
                is Route.System -> SystemScreen(r)
                is Route.Collection -> CollectionScreen(r, popup = true)
                Route.Genres -> GenresScreen()
                else -> {}
            }
        }
    }
}

// --- What the home layouts show -----------------------------------------------------------------------------

/** The picture behind it; none for a present, which doesn't say what is in it (NewWrap.kt). */
internal val HomeEntry.behind: File? get() = hero.takeUnless { NewWrap.hides(game) }

/** One thing on the home screen: a system, a collection, the genres, or the game you were last playing. */
data class HomeEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val short: String,
    val color: Color,
    val games: List<Game>,
    val hero: File?,
    val selected: Selected,
    val game: Game? = null,
    /** One of Tandem's own apps (OwnApps.kt). */
    val app: BuiltInApp? = null,
    val open: () -> Unit,
) {
    // Hashed from its key and words only: AnimatedContent keeps its entries in a hash map and hashed every game of an
    // entry (and each game's system) on every recomposition, about a sixth of the main thread coming back to the home.
    // Equal entries still hash the same.
    override fun hashCode(): Int = (key.hashCode() * 31 + title.hashCode()) * 31 + subtitle.hashCode()
}

/** [new] with the entries that did not change kept as they were ([carried]); what opening one does goes by the rest of it. */
internal fun carriedEntries(old: List<HomeEntry>, new: List<HomeEntry>): List<HomeEntry> = carried(old, new, { a, b -> a.copy(open = b.open) == b }) { it.key }

/** The Continue entry's key, whichever game it holds. */
private const val CONTINUE_ENTRY = "c:continue"

internal fun heroOf(games: List<Game>): File? {
    // Prefer the most recently played game's art, then any game with a hero or screenshot. A present's is not given away.
    val ordered = games.filterNot { NewWrap.has(it) }.byOnceDescending { it.meta.lastPlayed }
    for (g in ordered.take(40)) {
        val lib = Libraries.of(g) ?: continue
        (lib.hero(g) ?: lib.screenshot(g))?.let { return it }
    }
    return null
}

/**
 * What the home shows of [rows], in their order: an entry for the game to continue, one per system and per collection,
 * and one per game of a row of the player's own ([own]: their games, OwnRows.kt).
 */
@Composable
private fun homeEntries(libs: List<PlatformLibrary>, rows: List<RowSpec>, own: Map<String, List<Game>> = emptyMap()): List<HomeEntry> {
    val ctx = LocalContext.current
    // It follows games starting and closing.
    val now = nowPlaying()?.game
    val running = RunningGames.list
    // For the empty library's entry. The picker it opens stays the same across recompositions.
    val pick = rememberGameFolderPicker()
    // Hiding or unhiding a game changes counts, art and which systems show, so those are keys too.
    // The language is a key too: the entries carry their words.
    val bottom = LocalScreenSlot.current == ScreenSlot.Bottom
    val apps = OwnApps.home()
    return fromLibrary(libs, bottom, now, running, rows, own, io.github.zahakj.tandem.Privacy.view, LibraryScan.scanning, Lang.revision.intValue, apps, carry = ::carriedEntries) {
        // The game running now (Resume) when there is one, else the last played.
        val continuing = now ?: Collections.continuePlaying().firstOrNull()
        val resumes = runningOf(continuing) != null
        val collections = Collections.home()
        val genres = Collections.genres()
        buildList {
            fun systems() = libs.forEach { lib ->
                val games = Collections.visible(lib.games)
                // Systems whose games are all hidden stay out of sight, as on Shelves.
                if (games.isEmpty()) return@forEach
                add(
                    HomeEntry(
                        "s:${lib.platform.id}", lib.platform.name, Tx.p(R.plurals.home_games_count, games.size), lib.platform.shortName,
                        Palette.forName(lib.platform.id), games, heroOf(games), Selected.System(lib),
                    ) { ConsoleWorld.open(lib.platform.id) },
                )
            }
            for (row in rows) when (row.id) {
                "continue" -> continuing?.let { g ->
                    val lib = Libraries.of(g)
                    add(
                        HomeEntry(
                            // One key whichever game it holds, so the highlight stays on it when the game changes.
                            CONTINUE_ENTRY, g.title, Tx.s(if (resumes) R.string.home_entry_resume else R.string.home_entry_continue, g.platform.name), "▶", Palette.Mint, listOf(g),
                            lib?.keyArt(g, bottom), Selected.GameItem(g), game = g,
                        ) { NewWrap.press(ctx, g) },
                    )
                }
                "systems" -> systems()
                "collections" -> {
                    collections.forEach { c ->
                        add(
                            HomeEntry(
                                "col:${c.id}", c.title, Tx.p(R.plurals.home_games_count, c.games.size), c.title.take(1), c.color, c.games, heroOf(c.games),
                                Selected.Group(c.title, Tx.p(R.plurals.home_games_count, c.games.size), c.games, c.color, GroupTarget.Collection(c.id)),
                            ) { openFolder(Route.Collection(c.id)) },
                        )
                    }
                    if (genres.isNotEmpty()) {
                        val all = genres.values.flatten().distinct()
                        add(
                            HomeEntry(
                                "genres", Tx.s(R.string.home_genres), Tx.p(R.plurals.home_genres_count, genres.size), Tx.s(R.string.home_genres).take(1), Palette.Sky, all, heroOf(all),
                                Selected.Group(Tx.s(R.string.home_genres), Tx.p(R.plurals.home_genres_count, genres.size), all, Palette.Sky, GroupTarget.Genres),
                            ) { Nav.go(Route.Genres) },
                        )
                    }
                }
                else -> own[row.id]?.let { games ->
                    val color = OwnRows.color(row)
                    games.take(row.most).forEach { g ->
                        add(
                            HomeEntry(
                                GroupPaging.keyIn(row.id, g.key), g.title, g.platform.name, "▶", color, listOf(g), Libraries.of(g)?.keyArt(g, bottom),
                                Selected.GameItem(g), game = g,
                            ) { NewWrap.press(ctx, g) },
                        )
                    }
                    if (games.size > row.most) add(
                        HomeEntry(
                            GroupPaging.keyIn(row.id, OwnRows.ALL), Tx.s(R.string.home_stage_see_all), Tx.p(R.plurals.home_games_count, games.size), "…", color, games, heroOf(games),
                            Selected.Group(OwnRows.title(row), Tx.p(R.plurals.home_games_count, games.size), games, color, null),
                        ) { OwnRows.open(row) },
                    )
                }
            }
            // Rows of one's own with nothing in them just now: the systems, never a home that says there are no games.
            if (isEmpty()) systems()
            val any = isNotEmpty()
            // Nothing to show: one entry that says what to do, so the layout always has something to highlight.
            if (isEmpty()) {
                val hidden = libs.any { it.games.isNotEmpty() }
                val title = Tx.s(if (hidden) R.string.home_empty_hidden else R.string.home_empty_none)
                val detail = Tx.s(if (hidden) R.string.home_empty_hidden_detail else R.string.home_empty_none_detail)
                add(
                    HomeEntry(
                        "empty:rescan", title, detail, "?", Palette.Peach, emptyList(), null,
                        Selected.Setting(
                            title, Tx.s(if (hidden) R.string.home_empty_hidden_kind else R.string.home_empty_none_kind), detail, Palette.Peach,
                            Tx.s(if (hidden) R.string.home_empty_hidden_action else R.string.home_empty_none_action),
                        ),
                    ) { if (hidden) openSetting("play/privacy", ShowHiddenKey) else pick() },
                )
            }
            // Tandem's own apps that stand on the home come after the games.
            if (any) apps.forEach { a -> add(HomeEntry(a.key, a.title, a.blurb, a.title.take(1), a.color, emptyList(), null, a.onHomeSelected(), app = a) { a.open(ctx) }) }
        }
    }
}

/** Every home layout except Shelves (which lives in Screens.kt). */
@Composable
fun HomeLayout(libs: List<PlatformLibrary>, layout: String = Store.settings.look.homeLayout) {
    // The icon grid lives in IconGrid.kt, Orbit in Orbit.kt, Spotlight in SpotlightHome.kt, Stage in StageHome.kt.
    // A system's world is the Console's alone: any other layout leaves it.
    val games = layout in setOf("carousel", "list") && fromLibrary { Collections.visibleGames().isNotEmpty() }
    // (Not from a layout composed ahead while layouts are tried: LayoutSwitch does it when that one is put on.)
    val asleepAhead = LocalSlotAsleep.current
    // Put on from the Studio: the highlight is sent to the same thing before this layout composes, so it starts there
    // (a Carousel on the right reel and box) and not on its first item for a frame.
    if (Studio.open && layout == Store.settings.look.homeLayout && !asleepAhead()) Studio.layoutShown(layout)
    if (layout != "console" && ConsoleWorld.system != null) androidx.compose.runtime.SideEffect { if (!asleepAhead()) ConsoleWorld.reset() }
    // Coming back to Tandem while a game runs lands on its card (ConsoleWorld.kt).
    if (layout == "console") ConsoleLanding(libs)
    if (layout == "grid") return IconGridHome(libs)
    if (layout == "orbit") return OrbitHome(libs)
    if (layout == "spotlight") return SpotlightHome(libs)
    if (layout == "stage") return StageHome(libs)
    // Carousel, the cinema of games (CarouselHome.kt); with no games yet, the entries below say what to do.
    if (layout == "carousel" && games) return CarouselHome(libs)
    // Library, the power view of every game (LibraryHome.kt); with no games yet, the entries below say what to do.
    if (layout == "list" && games) return LibraryHome(libs)
    // A system's world on the Console (ConsoleWorld.kt); any other layout leaves it.
    val world = ConsoleWorld.system
    if (world != null && layout == "console") {
        val lib = libs.firstOrNull { it.platform.id == world }
        if (lib != null) return ConsoleWorldHome(lib)
    }
    // Prism's categories are its own: it knows Tandem's rows alone.
    if (layout == "prism") return PrismHome(homeEntries(libs, tandemRows()))
    val rows = if (layout == "console") RowPicker.onHome() else tandemRows()
    val base = homeEntries(libs, rows, ownRowGames(rows, libs))
    val entries = if (layout == "console") consoleEntries(base) else base
    // The Continue entry can keep the highlight while its game changes (the running one closed, say), and its card only
    // says what it holds when the highlight arrives: say the new game, so the other screen and Y act on it.
    val continuing = entries.firstOrNull { it.key == CONTINUE_ENTRY }
    LaunchedEffect(continuing?.game?.key) {
        if (!asleepAhead() && continuing != null && FocusMemory.get(Route.Home.key) == CONTINUE_ENTRY && Nav.route == Route.Home && !Nav.overlayOpen &&
            io.github.zahakj.tandem.Selection.current is Selected.GameItem
        ) io.github.zahakj.tandem.Selection.current = continuing.selected
    }
    // L1 / R1: the section before or after (Continue, the systems, the collections), wrapping round, from anywhere on
    // the home. Each card or row is one group and the D-pad already steps one, so the shoulders make the bigger jump.
    val latest = androidx.compose.runtime.rememberUpdatedState(entries)
    InterceptButtons(true) { b ->
        if ((b != io.github.zahakj.tandem.Button.L1 && b != io.github.zahakj.tandem.Button.R1) || !GroupPaging.free) return@InterceptButtons false
        val keys = latest.value.map { it.key }
        val route = Route.Home.key
        val now = FocusMemory.get(route)?.takeIf { it in keys } ?: GroupPaging.last.takeIf { it in keys }
        val to = GroupPaging.sectionJump(keys, now, if (b == io.github.zahakj.tandem.Button.R1) 1 else -1) ?: return@InterceptButtons true
        Sounds.page()
        FocusMemory.remember(route, to)
        Nav.focusTick++
        true
    }
    when (layout) {
        "carousel" -> HomeCarousel(entries)
        "list" -> HomeList(entries)
        else -> HomeConsole(entries, rows)
    }
}

private fun covers(games: List<Game>, n: Int = 3): List<File> = NewWrap.told(games).asSequence().mapNotNull { g -> Libraries.of(g)?.box(g) }.take(n).toList()

/** A home tile: a game tile for "continue", a folder-style tile for everything else. */
@Composable
private fun EntryTile(e: HomeEntry, modifier: Modifier, onFocus: () -> Unit) {
    val g = e.game
    if (g != null) {
        GameCard(g, modifier, onFocus = onFocus, onClick = e.open, titles = TitleSpot.HomeRow)
    } else {
        GroupCard(e.title, e.games, e.color, modifier, onFocus = onFocus, onClick = e.open)
    }
}

// --- Carousel -----------------------------------------------------------------------------------------------

/** One card in a coverflow. */
data class FlowItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val selected: Selected,
    val game: Game? = null,
    val games: List<Game> = emptyList(),
    val app: BuiltInApp? = null,
    val open: () -> Unit,
)

/** A card asked to the middle of a coverflow: a new one each time, so asking for the same card again counts. */
private class Aim(val index: Int)

/** Scrolls until card [i] is the one in the middle, starting over when another scroll cut in, but never against a finger. */
private suspend fun LazyListState.bringToMiddle(i: Int, slow: Boolean) {
    repeat(8) {
        try {
            if (slow && it < 5) animateScrollToItem(i) else scrollToItem(i)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Only the scroll was stopped, by another one; a newer highlight ends this for good.
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
        }
        androidx.compose.runtime.snapshotFlow { isScrollInProgress }.first { going -> !going }
        val me = layoutInfo.visibleItemsInfo.firstOrNull { c -> c.index == i }
        if (me != null && (abs(me.offset) <= 1 || (me.offset > 0 && !canScrollForward))) return
    }
}

/**
 * A coverflow: the highlighted card sits big in the middle, its neighbours turn away and shrink to the sides.
 * All the 3D work happens in graphics layers that read the scroll position, so moving costs no recomposition.
 */
@Composable
fun Coverflow(
    routeKey: String, items: List<FlowItem>, cardWidth: Dp, cardHeight: Dp, modifier: Modifier = Modifier,
    /** 0..1: the centred card turning away about its upright axis, for a box turned round to its back (Carousel). */
    turn: androidx.compose.runtime.State<Float>? = null,
) {
    val start = remember(routeKey) { items.indexOfFirst { it.key == FocusMemory.get(routeKey) }.coerceAtLeast(0) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    // Up from the dock (Down from one at the top) is the card the highlight left, in the middle, and not the one that happens to
    // stand over the dock's tile.
    val left = rememberRowFocus()
    val night = Palette.Night.copy(alpha = 1f)
    val still = Motion.style == AnimationStyle.Off
    // The highlighted card is always the one in the middle. Flipping fast, the row's own scroll to keep the highlight in
    // sight could stop the one bringing it to the middle, and the row came to rest a few cards away from the highlight
    // (and from the other screen, which shows the highlight): it is asked for again until the card is there.
    val aim = remember(state) { mutableStateOf<Aim?>(null) }
    val slow = androidx.compose.runtime.rememberUpdatedState(!still)
    androidx.compose.runtime.LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { aim.value }.collectLatest { a -> if (a != null) state.bringToMiddle(a.index, slow.value) }
    }
    // Swiped by hand, the row comes to rest on another card: that one takes the highlight.
    val latest = androidx.compose.runtime.rememberUpdatedState(items)
    androidx.compose.runtime.LaunchedEffect(state) {
        state.interactionSource.interactions.collectLatest { x ->
            if (x !is DragInteraction.Stop && x !is DragInteraction.Cancel) return@collectLatest
            // A fling starts just after the finger lifts.
            kotlinx.coroutines.delay(50)
            androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.first { !it }
            val info = state.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val at = info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) } ?: return@collectLatest
            val key = latest.value.getOrNull(at.index)?.key ?: return@collectLatest
            if (FocusMemory.get(routeKey) == key) aim.value = Aim(at.index)
            else { FocusMemory.remember(routeKey, key); Nav.focusTick++ }
        }
    }
    // A jump (L2 / R2, Surprise me) moves the remembered item; bring it to the middle so it can take the focus.
    androidx.compose.runtime.LaunchedEffect(Nav.focusTick) {
        val i = items.indexOfFirst { it.key == FocusMemory.get(routeKey) }
        if (i >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == i }) state.scrollToItem(i)
    }
    BoxWithConstraints(modifier) {
        // Less room than the cards are tall: smaller, never flatter.
        val fit = ((maxHeight - FocusRoom * 2) / cardHeight).coerceIn(0.1f, 1f)
        val wide = cardWidth * fit
        val tall = cardHeight * fit
        // With a shape of cover chosen (CoverShape), every card has a place of one width, which the row brings to the middle:
        // one as wide as a square cover is at the cards' height, when squares were chosen. As the box, the card is its place.
        val shapes = items.mapNotNull { it.game?.platform?.id }.distinct().map { CoverShape.forSystem(it) }
        val slot = if (shapes.all { it == CoverShape.Box }) null else if (CoverShape.Square in shapes) maxOf(wide, tall) else wide
        val side = ((maxWidth - (slot ?: wide)) / 2).coerceAtLeast(0.dp)
        // Offsets in the list run from its start: in right to left that is the right, so the turn and pull flip.
        val sign = startSign
        LazyRow(
            Modifier.fillMaxSize().fadingEdges(state, horizontal = true, length = 48.dp).focusRow(left, upDown = true),
            state = state,
            contentPadding = PaddingValues(horizontal = side, vertical = FocusRoom),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                // Keep cover proportions: the card is its cover's shape (as wide as it can be in the slot), not the slot's.
                val ctx = LocalContext.current
                val kept = if (Store.settings.keepCoverRatio) item.game?.let { g -> CoverArts.of(ctx, g)?.let { CoverArts.shapeOf(it) } } else null
                // A cover in the shape the player chose stands in it, as tall as the cards beside it.
                val chosen = if (slot != null) item.game?.let { CoverArts.chosen(ctx, it) } else null
                val (itemWidth, itemHeight) = (chosen?.within(slot ?: wide, tall) ?: kept?.fit(wide, tall))?.let { it.width to it.height } ?: (wide to tall)
                val layer = Modifier.graphicsLayer {
                    val info = state.layoutInfo
                    val me = info.visibleItemsInfo.firstOrNull { it.index == i } ?: return@graphicsLayer
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val d = ((me.offset + me.size / 2f - center) / me.size).coerceIn(-3f, 3f)
                    val a = abs(d)
                    rotationY = (-d * 38f).coerceIn(-55f, 55f) * sign
                    val s = (1f - 0.14f * a).coerceAtLeast(0.66f)
                    scaleX = s; scaleY = s
                    translationX = -d * size.width * 0.14f * sign
                    // Opaque until the far edge: the cards beside the middle step back under a veil (below), never by
                    // letting the wallpaper through.
                    alpha = (1f - (a - 2f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                    cameraDistance = 14f * density
                    // The centred card turns edge-on as its back turns in (drawn over it by the caller).
                    val t = turn?.value ?: 0f
                    if (t > 0f && a < 0.5f) {
                        rotationY += -180f * t.coerceAtMost(0.5f) * sign
                        if (t >= 0.5f) alpha = 0f
                    } else if (t > 0f && a < 1.6f) alpha *= 1f - t

                }
                val veil = Modifier.drawWithContent {
                    drawContent()
                    val info = state.layoutInfo
                    val me = info.visibleItemsInfo.firstOrNull { it.index == i } ?: return@drawWithContent
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val a = abs((me.offset + me.size / 2f - center) / me.size).coerceIn(0f, 3f)
                    if (a > 0.05f) drawRoundRect(
                        night, alpha = (a * 0.22f).coerceAtMost(0.5f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(Themes.live.corner.dp.toPx()),
                        topLeft = androidx.compose.ui.geometry.Offset((size.width - itemWidth.toPx()) / 2f, (size.height - itemHeight.toPx()) / 2f),
                        size = androidx.compose.ui.geometry.Size(itemWidth.toPx(), itemHeight.toPx()),
                    )
                }
                Box((if (slot != null) Modifier.width(slot) else Modifier).then(layer).then(veil), contentAlignment = Alignment.Center) {
                    val focusMe = Modifier.size(itemWidth, itemHeight).rowItem(left, item.key).remembersFocus(routeKey, item.key, i == start)
                    val onFocus = {
                        FocusMemory.remember(routeKey, item.key)
                        if (routeKey == Route.Home.key) GroupPaging.last = item.key
                        io.github.zahakj.tandem.Selection.current = item.selected
                        aim.value = Aim(i)
                    }
                    val g = item.game
                    if (g != null) GameCard(g, focusMe, onFocus = onFocus, onClick = item.open, titles = TitleSpot.HomeRow, fill = true, only = chosen)
                    else if (item.app != null) OwnAppCard(item.app, focusMe, onFocus = onFocus, onClick = item.open)
                    else GroupCard(item.title, item.games, item.color, focusMe, onFocus = onFocus, onClick = item.open)
                }
            }
        }
    }
}

/** The name and details of the centred card, under a coverflow. */
@Composable
internal fun FlowCaption(title: String, subtitle: String, color: Color) {
    val waits = Tx.s(R.string.tune_wrap_waits)
    AnimatedContent(title to subtitle, transitionSpec = { NewWrap.names((initialState.first == waits) != (targetState.first == waits)) }, label = "caption") { (t, s) ->
        Column(Modifier.fillMaxWidth().riseIn(t, 0, 12.dp, spec = Flair.quick), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(s, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
        }
    }
}

/**
 * The shoulders' strip over the home: its sections (Continue, Systems, Collections) with the one the highlight is in
 * lit (GroupStrip.kt); a tap on one goes to its first card.
 */
@Composable
private fun HomeStrip(entries: List<HomeEntry>, current: String?, modifier: Modifier) {
    val sections = remember(entries, Lang.revision.intValue) { homeSections(entries) }
    val at = current?.let { GroupPaging.section(it) }
    GroupStrip(sections, sections.firstOrNull { GroupPaging.section(it.key) == at }?.key, modifier, chips = 4) { key ->
        Sounds.page()
        FocusMemory.remember(Route.Home.key, key)
        Nav.focusTick++
    }
}

@Composable
private fun HomeCarousel(entries: List<HomeEntry>) {
    val items = entries.map { e -> FlowItem(e.key, e.title, e.subtitle, e.color, e.selected, e.game, e.games, e.app, e.open) }
    val middle = GroupPaging.middle(entries.map { it.key }, FocusMemory.get(Route.Home.key), GroupPaging.last)
    val current = entries.firstOrNull { it.key == middle }
    val now = if (Store.settings.look.nowPlaying) nowPlaying() else null
    Column(Modifier.fillMaxSize()) {
        if (Store.settings.look.dockTop) DockBar()
        NowPlayingSlot(now)
        Coverflow(Route.Home.key, items, 190.dp, 190.dp, Modifier.fillMaxWidth().weight(1f))
        // Read Selection so the caption follows focus.
        val sel = io.github.zahakj.tandem.Selection.current
        val shown = entries.firstOrNull { it.selected == sel } ?: current
        if (shown != null) FlowCaption(nameOf(shown.game, shown.title), shown.subtitle, shown.color)
        // The shoulders' strip: the sections under the cards (it steps aside for the Now playing card, which needs the room).
        if (now == null) HomeStrip(
            entries, entries.firstOrNull { it.selected == sel }?.key ?: GroupPaging.last ?: shown?.key,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
        )
        Spacer(Modifier.height(10.dp))
        HomeDock()
    }
}

// --- List ---------------------------------------------------------------------------------------------------

/** One row in a list layout: small art, a name, a line of details and a value on the right. */
@Composable
private fun ListRow(
    title: String, detail: String, value: String?, color: Color, modifier: Modifier,
    art: @Composable () -> Unit, onFocus: () -> Unit, onLong: (() -> Unit)? = null, onClick: () -> Unit,
) {
    FocusCard(modifier.fillMaxWidth().height(58.dp), glow = color, shape = RoundedCornerShape(16.dp), onFocus = onFocus, entry = true, onLongPress = onLong, onClick = onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))) { art() }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value != null) ValueChip(value, color)
        }
    }
}

@Composable
private fun EntryArt(e: HomeEntry) {
    val g = e.game
    if (g != null) { GameArt(g, wraps = true); return }
    val cover = remember(e.key, io.github.zahakj.tandem.inside.GamePictures.revision, NewWrap.waits) { covers(e.games, 1).firstOrNull() }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(e.color, e.color.copy(alpha = 0.4f)))), contentAlignment = Alignment.Center) {
        if (cover != null) AsyncImage(Images.fresh(cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(e.short.take(3), style = MaterialTheme.typography.labelLarge, color = Palette.OnAccent)
    }
}

@Composable
private fun HomeList(entries: List<HomeEntry>) {
    val route = Route.Home.key
    var focusedKey by remember { mutableStateOf(FocusMemory.get(route) ?: entries.firstOrNull()?.key) }
    val focused = entries.firstOrNull { it.key == focusedKey } ?: entries.firstOrNull()
    val listState = rememberLazyListState()
    // L1 / R1 move the remembered row (maybe one scrolled away): bring it into view so it can take the focus.
    val nowRow = if (Store.settings.look.nowPlaying && nowPlaying() != null) 1 else 0
    val rows = androidx.compose.runtime.rememberUpdatedState(entries)
    val known = remember { { key: String -> rows.value.any { it.key == key } || key.startsWith("app:") || key.startsWith("now:") } }
    KeepInView(listState, Nav.focusTick.let { entries.indexOfFirst { it.key == FocusMemory.get(route) }.let { i -> if (i < 0) -1 else i + nowRow } })
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Box(Modifier.weight(1.1f).fillMaxHeight()) {
          val dockRoom = remember { androidx.compose.runtime.mutableIntStateOf(0) }
          LazyColumn(
            Modifier.fillMaxSize().padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { dockRoom.intValue.toDp() }).fadingEdges(listState),
            state = listState,
            contentPadding = PaddingValues(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (Store.settings.look.nowPlaying) nowPlaying()?.let { r -> item("now") { NowPlayingCard(r) } }
            itemsIndexed(entries, key = { _, e -> e.key }) { i, e ->
                ListRow(
                    nameOf(e.game, e.title), e.subtitle, e.short.takeIf { e.game == null && e.short.length > 1 }, e.color,
                    Modifier.remembersFocus(route, e.key, i == 0, known), art = { EntryArt(e) },
                    onFocus = { FocusMemory.remember(route, e.key); GroupPaging.last = e.key; focusedKey = e.key; io.github.zahakj.tandem.Selection.current = e.selected },
                    onClick = e.open,
                )
            }
            item("dock") { DockBar(inList = true) }
        }
        StudioDockAhead(listState, dockRoom) }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(0.9f).fillMaxHeight().padding(top = FocusRoom, bottom = 22.dp, end = 8.dp).clip(RoundedCornerShape(24.dp))) {
            if (focused != null) EntryPreview(focused)
            // Where L1 and R1 go, over the preview of the row they move from.
            HomeStrip(entries, focused?.key, Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 12.dp, end = 12.dp).darkChip().padding(horizontal = 6.dp, vertical = 4.dp))
        }
    }
}

/** A big preview of a home entry: its art, a fan of covers and its name. */
@Composable
private fun EntryPreview(e: HomeEntry) {
    AnimatedContent(e, transitionSpec = { fadeIn(Motion.fade(260)) togetherWith fadeOut(Motion.fade(160)) }, label = "preview") { entry ->
        Box(Modifier.fillMaxSize().background(Palette.Card.copy(alpha = 0.7f))) {
            val hero = entry.behind
            if (hero != null) KenBurns(hero, Modifier.fillMaxSize().fadeMask(0.25f to 1f, 1f to 0f), moving = Store.settings.look.kenBurns, screen = LocalScreenSlot.current.art.takeIf { entry.game != null })
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp)) {
                if (entry.game == null) CoverFan(remember(entry.key, io.github.zahakj.tandem.inside.GamePictures.revision, NewWrap.waits) { covers(entry.games) }, spread = 1.2f, modifier = Modifier.fillMaxWidth().height(110.dp).riseIn(entry.key).floating(entry.key.hashCode(), bob = 4.dp))
                Spacer(Modifier.height(10.dp))
                Text(nameOf(entry.game, entry.title), Modifier.riseIn(entry.key, 1, 14.dp), style = MaterialTheme.typography.headlineSmall.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entry.subtitle, style = MaterialTheme.typography.titleSmall, color = entry.color, maxLines = 1)
            }
        }
    }
}

// --- Console ------------------------------------------------------------------------------------------------

/**
 * Console home: a dashboard with one strong focal point. Tabs along the top name the home's sections (Continue,
 * Systems, Collections; L1 / R1 step through them, as tabs do). Under them the highlighted thing speaks: its key art
 * fills the screen behind, its name (or the game's logo) stands large over a line of facts, its story in a card beside them (its own
 * line, Continue · its system, rides beside the tabs). Along the bottom runs one row, the current section's, every tile the same size (only the
 * highlighted one grows): on Continue the last games played, then the systems and the collections. Left / Right
 * past either end of a row carry on into the next section, so the D-pad alone reaches everything.
 *
 * Cheap: the row is one LazyRow, the backdrop one picture cross-fading once the highlight rests, the words a cross-fade.
 */
@Composable
private fun HomeConsole(entries: List<HomeEntry>, rows: List<RowSpec>) {
    val route = Route.Home.key
    var focusedKey by remember { mutableStateOf(FocusMemory.get(route)?.takeIf { k -> entries.any { it.key == k } } ?: entries.firstOrNull()?.key) }
    // L1 / R1 (HomeLayout) and a tab tap move the remembered entry and tick: follow it to its section. Moving along a
    // row stays in its section, so the section is derived: the home recomposes when it changes, not on every step.
    val remembered = Nav.focusTick.let { FocusMemory.get(route) }
    val own by remember(entries, remembered) {
        androidx.compose.runtime.derivedStateOf { GroupPaging.section(entries.firstOrNull { it.key == remembered }?.key ?: focusedKey ?: "") }
    }
    // The Studio, with the systems' icon art held: the tab that has those icons is the one on show, and the highlight
    // is back where it was after.
    val systems = Studio.systemsHeld && entries.any { GroupPaging.section(it.key) == GroupPaging.SYSTEMS }
    // With Home rows held, the row under the Studio's highlight; the first while it is on one with nothing to show.
    val first = if (Studio.rowsHeld) (entries.firstOrNull { GroupPaging.section(it.key) == RowPicker.shownId } ?: entries.firstOrNull { !it.key.startsWith("empty:") })?.let { GroupPaging.section(it.key) } else null
    val section = if (systems) GroupPaging.SYSTEMS else first ?: own
    val shownSystems = remember { BooleanArray(1) }
    val stood = systems || first != null
    LaunchedEffect(stood) {
        if (stood) shownSystems[0] = true else if (shownSystems[0]) { shownSystems[0] = false; Nav.focusTick++ }
    }
    val sections = remember(entries, rows, Lang.revision.intValue) { homeSections(entries, rows) }
    val order = sections.map { GroupPaging.section(it.key) }
    val row = remember(entries, section) { entries.filter { GroupPaging.section(it.key) == section && !it.key.startsWith("empty:") }.ifEmpty { entries } }
    // What the words and the backdrop show: the highlight once it rests, so skimming the row loads no art. Watched in
    // an effect, so a step along the row recomposes none of this.
    var rested by remember { mutableStateOf(entries.firstOrNull { it.key == focusedKey } ?: entries.firstOrNull()) }
    // A row held in the Studio speaks through its first game, not through the highlight it left in another row.
    val leads = if (first != null) row.firstOrNull()?.key else null
    LaunchedEffect(entries, leads) {
        androidx.compose.runtime.snapshotFlow { entries.firstOrNull { it.key == (leads ?: focusedKey) } ?: entries.firstOrNull() }
            .distinctUntilChangedBy { it?.key to it?.hero }
            .collectLatest { f -> if (rested != null && (rested?.key != f?.key || rested?.hero != f?.hero)) delay(140); rested = f }
    }
    // The rested entry as the entries have it now: a language change rebuilds their words (Continue · its system).
    val shown = rested?.let { r -> entries.firstOrNull { it.key == r.key && it.hero == r.hero } ?: r }

    Box(Modifier.fillMaxSize()) {
        shown?.let { StudioStill { ConsoleBackdrop(it) } }
        Column(Modifier.fillMaxSize()) {
            if (Store.settings.look.dockTop) DockBar()
            if (Studio.rowsHeld) RowHandles(20.dp, Modifier.padding(top = 6.dp))
            else ConsoleTabs(
                sections, sections.firstOrNull { GroupPaging.section(it.key) == section }?.key, Modifier.padding(start = 26.dp, end = 26.dp, top = 6.dp),
                // The highlighted game's system rides on the tabs' line, leaving its room to the logo: its system alone,
                // since the tab beside it already says Continue (and the hero says Playing now for a running game).
                shown?.let { e -> e.game?.let { g -> g.platform.name to e.color } },
                live = liveTab(sections, entries),
                kickerLive = runningOf(shown?.game) != null,
                scrolls = rows.any { it.own },
                shortKicker = shown?.game?.platform?.shortName,
            )
            // The focal words take the room between the tabs and the row, sized to it: the row and the dock always fit.
            ConsoleWordsRoom(Modifier.weight(1f)) { room -> shown?.let { ConsoleWords(it, Modifier.fillMaxWidth(), room) } }
            val sign = startSign.toInt()
            AnimatedContent(
                section, label = "console-row",
                transitionSpec = {
                    val dir = (if (order.indexOf(targetState) > order.indexOf(initialState)) 1 else -1) * sign
                    Motion.turn(dir, wide = true)
                },
            ) { s ->
                val items = if (s == section) row else entries.filter { GroupPaging.section(it.key) == s }
                ConsoleRow(items, entries, route) { e ->
                    if (systems) return@ConsoleRow
                    FocusMemory.remember(route, e.key); GroupPaging.last = e.key; focusedKey = e.key
                    // The other screen's details follow once a held D-pad rests (Selection.follow), as on every layout.
                    io.github.zahakj.tandem.Selection.follow { io.github.zahakj.tandem.Selection.current = e.selected }
                }
            }
            HomeDock()
        }
    }
}

/**
 * The tabs: the home's sections, the current one lit in its colour and underlined, L1 and R1 either side. [live]: the
 * tab whose row leads with a game running now, which carries its pulse (seen from any tab); [kickerLive]: the kicker is
 * that game's, so its dot pulses too. [scrolls]: rows of the player's own are among them, as many as they like: the tabs
 * scroll between L1 and R1, the current one always in view. A single section has nothing to switch to: no tab and no L1
 * or R1, only the kicker.
 */
@Composable
internal fun ConsoleTabs(sections: List<StripGroup>, current: String?, modifier: Modifier, kicker: Pair<String, Color>? = null, live: String? = null, kickerLive: Boolean = false, scrolls: Boolean = false, /** The kicker where the tabs leave no room for all of it. */ shortKicker: String? = null) {
    val alone = sections.size < 2
    if (alone && kicker == null) { Spacer(modifier.height(34.dp)); return }
    // Over bright art a band from the top edge deepens behind the tabs and the kicker (ArtSpot), and their shadows grow.
    val spot = rememberArtSpot()
    Row(modifier.height(34.dp).artScrim(spot, ArtScrim.Top), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      ProvideArtNeed(spot) {
        if (!alone) Box(Modifier.awayWhileTrying()) { ButtonHint("L1", "", Palette.Lavender) }
        val tab: @Composable (StripGroup) -> Unit = { s ->
            val on = s.key == current
            val lit by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, Motion.soft(), label = "console-tab")
            Column(
                Modifier.swallowTaps { Sounds.page(); FocusMemory.remember(Route.Home.key, s.key); Nav.focusTick++ },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.SemiBold).overArt(),
                        color = androidx.compose.ui.graphics.lerp(Palette.Text.copy(alpha = if (Themes.live.dark) 0.62f else 0.85f), Palette.Text, lit), maxLines = 1,
                    )
                    if (s.key == live) {
                        Spacer(Modifier.width(7.dp))
                        LiveDot(size = 8.dp)
                    }
                }
                Box(Modifier.padding(top = 3.dp).height(3.dp).width(28.dp).graphicsLayer { scaleX = lit; alpha = lit }.clip(CircleShape).background(s.color))
            }
        }
        if (alone) Unit
        else if (scrolls) {
            val state = rememberLazyListState()
            KeepInView(state, sections.indexOfFirst { it.key == current }, room = 40.dp)
            LazyRow(Modifier.weight(3f, fill = false).fadingEdges(state, horizontal = true, dpad = false), state = state, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                items(sections.size, key = { GroupPaging.section(sections[it].key) }) { tab(sections[it]) }
            }
        } else for (s in sections) tab(s)
        if (!alone) Box(Modifier.awayWhileTrying()) { ButtonHint("R1", "", Palette.Lavender) }
        // In the theme's text colour on a dot of the game's: a coloured word vanished on bright key art (seen on a Duo).
        if (kicker != null) {
            // The dot keeps to its name, as in a section's heading (SectionTitle). No room for the short name either: neither is there, not one letter of it.
            val named = MaterialTheme.typography.labelLarge.overArt()
            val short = shortKicker ?: kicker.first
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val density = LocalDensity.current
            val least = remember(short, named, density) { measurer.measure(short, named, maxLines = 1, softWrap = false).size.width + with(density) { (if (alone) 15.dp else 25.dp).roundToPx() } }
            Row(Modifier.weight(1f, fill = false).layout { m, c -> if (!alone && c.maxWidth < least) layout(0, 0) {} else m.measure(c).let { p -> layout(p.width, p.height) { p.place(0, 0) } } }.padding(start = if (alone) 0.dp else 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (kickerLive) LiveDot(size = 8.dp) else Box(Modifier.size(8.dp).clip(CircleShape).background(kicker.second))
                EitherText(kicker.first, short, named, Palette.Text, Modifier.weight(1f, fill = false))
            }
        }
      }
    }
}

/** The highlighted thing's key art behind everything, up under the top bar, quiet where the words sit and at the bottom. */
@Composable
internal fun ConsoleBackdrop(e: HomeEntry) {
    // Quietest where the words sit: the start side (the right in right to left).
    val rtl = isRtl
    val under = Modifier.fillMaxSize().layout { m, c ->
        val extra = TopBarHeight.roundToPx()
        val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, c.maxHeight + extra))
        layout(c.maxWidth, c.maxHeight) { p.place(0, -extra) }
    }
    KeyedContent(e, under, contentKey = { it.key to it.behind }, transitionSpec = { fadeIn(Motion.fade(450)) togetherWith fadeOut(Motion.fade(300)) }, label = "console-bg") { entry ->
        val hero = entry.behind
        // The art takes the whole screen on the theme's night, opaque: it never mixes with the wallpaper, and it fades
        // into the night towards the words and the row (no band, the night is the art's own ground). A thing with no
        // art leaves the wallpaper be.
        Box(Modifier.fillMaxSize().then(if (hero != null) Modifier.background(Palette.Night.copy(alpha = 1f)) else Modifier)) {
            if (hero != null) Box(Modifier.fillMaxSize().fadeMask(listOf(0f to 0.7f, 0.14f to 1f, 0.5f to 0.92f, 0.8f to 0.4f, 1f to 0.18f), if (rtl) listOf(0f to 1f, 0.45f to 1f, 1f to 0.5f) else listOf(0f to 0.5f, 0.55f to 1f))) {
                KenBurns(hero, Modifier.fillMaxSize(), moving = Store.settings.look.kenBurns, screen = LocalScreenSlot.current.art.takeIf { entry.game != null })
            }
        }
    }
}

/**
 * The room for [ConsoleWords] between the tabs and the row: over bright art a soft scrim of the art's own dark colour
 * gathers behind the logo and facts (the start side, low), as deep as the art there needs (ArtSpot).
 */
@Composable
internal fun ConsoleWordsRoom(modifier: Modifier, content: @Composable (Dp) -> Unit) {
    val dark = Themes.live.dark
    val spot = rememberArtSpot(ConsoleWordsRegion)
    BoxWithConstraints(modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp).let { if (dark) it.artScrim(spot, ArtScrim.Soft) else it }, contentAlignment = Alignment.BottomStart) {
        val room = maxHeight
        // In a light look the words lay their own pane (ConsoleWords).
        if (dark) ProvideArtNeed(spot) { content(room) } else content(room)
    }
}

/** Where the logo and facts sit in [ConsoleWordsRoom]: the start 62 %, the lower part. */
private val ConsoleWordsRegion = androidx.compose.ui.geometry.Rect(0f, 0.3f, 0.62f, 1f)

/**
 * The focal words: the logo or the name and a line of facts (the game's own line rides on the tabs). No story: Console
 * stays clean, the games, the dock and the name, and the details screen or the Read button tells it.
 */
@Composable
internal fun ConsoleWords(e: HomeEntry, modifier: Modifier, room: Dp) {
    // The facts line and the gaps take about 32 dp; the logo gets the rest (36 to 120 dp).
    val logoMax = (room.value - 32f).toInt().coerceIn(36, 120)
    val spot = rememberArtSpot()
    KeyedContent(e, modifier, contentKey = { it.key }, transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(120)) }, label = "console-words", room = PaneReach) { entry ->
        val g = entry.game
        val live = runningOf(g)
        // A running game has a line more: with large text the gaps give way, not the buttons at the bottom.
        val tight = live != null && LocalDensity.current.fontScale > 1.1f
        Row(verticalAlignment = Alignment.Bottom) {
            LogoAndLines(spot, own = g != null && hasLogo(g), Modifier.fillMaxWidth(0.62f), gap = if (tight) 1.dp else 4.dp, logo = {
                // A game running now: its live line and what A and Y do take the facts' and the story's room.
                if (g != null) HeroLogo(g, Modifier.riseIn(entry.key, 1, 14.dp).widthIn(max = 440.dp).lightLogoShade(g), maxHeight = if (live != null) (room.value - 92f).toInt().coerceIn(36, 120) else logoMax, textColor = Palette.Text, start = true)
            }) {
                if (g != null && live != null) {
                    LiveLine(live, Modifier.riseIn(entry.key, 2, 12.dp))
                    if (!tight) Spacer(Modifier.height(2.dp))
                    LiveActions(live, Modifier.riseIn(entry.key, 3, 12.dp))
                } else if (g != null) {
                    val m = g.said
                    val facts = listOfNotNull(m.year?.toString(), m.developer?.trim()?.ifEmpty { null }, m.genres.firstOrNull()?.let { io.github.zahakj.tandem.Collections.tidyGenre(it) })
                        .plus(listOfNotNull(m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) }, m.lastPlayed.takeIf { it > 0 }?.let { playedAgo(it) }))
                    if (facts.isNotEmpty()) Text(facts.joinParts(), Modifier.riseIn(entry.key, 2, 12.dp), style = MaterialTheme.typography.titleSmall.overArt(), color = Palette.Text.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    // Where the row leaves little room the name is smaller and the line under it goes: never cut through.
                    ShrinkText(entry.title, MaterialTheme.typography.displaySmall.forNames().overArt(), Modifier.riseIn(entry.key, 1, 14.dp), maxLines = 1, minScale = 0.45f, color = Palette.Text)
                    Text(entry.subtitle, Modifier.wholeOrGone().riseIn(entry.key, 2, 12.dp), style = MaterialTheme.typography.titleSmall.overArt(), color = Palette.Text.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(if (tight) 0.dp else 6.dp))
            }
        }
    }
}

/** "● PLAYING NOW · 42:13 this session · Peanuts+" over the art: the dot pulses, the time counts. */
@Composable
private fun LiveLine(r: io.github.zahakj.tandem.RunningGame, modifier: Modifier) {
    val clock = rememberRunClock(r)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LiveDot(size = 10.dp)
        Spacer(Modifier.width(9.dp))
        // In the theme's text colour beside the mint dot: a coloured word can vanish on bright key art.
        Text(
            Tx.s(R.string.home_live_now).uppercase(Lang.locale), style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold).overArt(),
            color = Palette.Text, maxLines = 1,
        )
        val rest = listOfNotNull(clock?.let { Tx.s(R.string.home_resume_session, it) }, r.appName)
        Text(
            " · " + rest.joinParts(), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall.overArt(),
            color = Palette.Text.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * What A and Y do for the game running now, in the hero rather than on a card of their own: A resumes it, Y closes it
 * (asked in the hint itself, CloseHint). On a dark chip like the Resume page's; each hint taps as its button.
 */
@Composable
private fun LiveActions(r: io.github.zahakj.tandem.RunningGame, modifier: Modifier) {
    // On two screens the lower one says them (KeyHints): no empty chip on the art.
    if (!hintsHere()) return
    HomeHints.SaysA()
    FitHints(modifier.darkChip().padding(start = 14.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)) {
        ButtonHint("A", Tx.s(R.string.home_resume_hint_resume), Palette.Mint)
        CloseHint(r)
    }
}

/**
 * One section's row. Every tile is the same
 * square (covers fill it by the cover rule), so the row is even. Left / Right past an end go on to the next section.
 */
@Composable
internal fun ConsoleRow(items: List<HomeEntry>, all: List<HomeEntry>, route: String, onFocus: (HomeEntry) -> Unit) {
    val state = rememberLazyListState()
    val start = items.indexOfFirst { it.key == FocusMemory.get(route) }.coerceAtLeast(0)
    LaunchedEffect(items.firstOrNull()?.key) { if (start > 0) state.scrollToItem(start) }
    KeepInView(state, Nav.focusTick.let { items.indexOfFirst { it.key == FocusMemory.get(route) } })
    val keys = all.map { it.key }
    LazyRow(
        Modifier.fillMaxWidth().fadingEdges(state, horizontal = true).focusRow()
            .onPreviewKeyEvent { k ->
                if (k.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val step = k.sideStep()
                val at = items.indexOfFirst { it.key == FocusMemory.get(route) }
                if (step == 0 || at < 0) return@onPreviewKeyEvent false
                if ((step > 0 && at == items.lastIndex) || (step < 0 && at == 0)) {
                    val to = GroupPaging.sectionJump(keys, items[at].key, step) ?: return@onPreviewKeyEvent false
                    // Going back lands on the end of the section before, going on on the start of the next.
                    val target = if (step < 0) all.lastOrNull { GroupPaging.section(it.key) == GroupPaging.section(to) }?.key ?: to else to
                    FocusMemory.remember(route, target); Nav.focusTick++
                    true
                } else false
            },
        state = state,
        contentPadding = PaddingValues(start = 30.dp, end = 30.dp, top = FocusRoom, bottom = FocusRoom - 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        itemsIndexed(items, key = { _, e -> e.key }) { i, e ->
            val focusMe = Modifier.remembersFocus(route, e.key, i == 0)
            val g = e.game
            // Every tile the same size: only the highlighted one grows (FocusCard). No lift of its own on top: a card
            // standing higher than its neighbours made them "below" it, so Down slid along the row instead of reaching
            // the dock.
            val live = runningOf(g)
            // A game running now says so on its card; its long press opens its options, since Y there closes it.
            if (g != null && live != null) GameCard(
                g, focusMe.size(116.dp), onFocus = { onFocus(e) }, onClick = e.open, titles = TitleSpot.HomeRow,
                onLongPress = { Nav.openMenu(g) },
                badge = { LiveBadge(live, Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp), compact = true) },
            )
            else if (g != null) GameCard(g, focusMe.size(116.dp), onFocus = { onFocus(e) }, onClick = e.open, titles = TitleSpot.HomeRow)
            else if (e.app != null) OwnAppCard(e.app, focusMe.size(116.dp), onFocus = { onFocus(e) }, onClick = e.open)
            else GroupCard(e.title, e.games, e.color, focusMe.size(116.dp), onFocus = { onFocus(e) }, onClick = e.open, subtitle = e.subtitle)
        }
    }
}

// --- Game views ---------------------------------------------------------------------------------------------

/** A system or collection as a list: compact rows on the left, the highlighted game's art and story on the right. */
@Composable
fun GameListView(routeKey: String, folders: List<GroupItem>, games: List<Game>) {
    val ctx = LocalContext.current
    var focusedGame by remember { mutableStateOf<Game?>(games.firstOrNull { it.key == FocusMemory.get(routeKey) } ?: games.firstOrNull()) }
    val start = remember(routeKey) { (folders.map { it.key } + games.map { it.key }).indexOf(FocusMemory.get(routeKey)).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    // A jump (L2 / R2, Surprise me) moves the remembered item; bring it into view so it can take the focus.
    val jumpKeys = remember(folders, games) { folders.map { it.key } + games.map { it.key } }
    KeepInView(listState, Nav.focusTick.let { jumpKeys.indexOf(FocusMemory.get(routeKey)) })
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        LazyColumn(
            Modifier.weight(1.15f).fillMaxHeight().fadingEdges(listState),
            state = listState,
            contentPadding = PaddingValues(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(folders, key = { _, f -> f.key }, contentType = { _, _ -> "folder" }) { i, f ->
                val cover = remember(f.key, io.github.zahakj.tandem.inside.GamePictures.revision, NewWrap.waits) { covers(f.games, 1).firstOrNull() }
                ListRow(
                    f.title, f.subtitle, "${f.games.size}", f.color, Modifier.remembersFocus(routeKey, f.key, i == 0),
                    art = {
                        Box(Modifier.fillMaxSize().background(f.color.copy(alpha = 0.6f))) {
                            if (cover != null) AsyncImage(Images.fresh(cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    },
                    onFocus = { FocusMemory.remember(routeKey, f.key); focusedGame = null; io.github.zahakj.tandem.Selection.current = Selected.Group(f.title, f.subtitle, f.games, f.color, f.target) },
                    onClick = { openFolder(f.route) },
                )
            }
            itemsIndexed(games, key = { _, g -> g.key }, contentType = { _, _ -> "game" }) { i, g ->
                val m = g.said
                val detail = listOfNotNull(g.platform.shortName, m.year?.toString(), m.genres.firstOrNull(), m.developer).joinParts()
                ListRow(
                    nameOf(g) + if (m.favorite) "  ♥" else "", detail,
                    if (m.playSeconds > 0) formatPlayLong(m.playSeconds) else null, Palette.forName(g.platform.id),
                    Modifier.remembersFocus(routeKey, g.key, folders.isEmpty() && i == 0),
                    art = { GameArt(g, wraps = true) },
                    onFocus = { FocusMemory.remember(routeKey, g.key); focusedGame = g; io.github.zahakj.tandem.Selection.current = Selected.GameItem(g) },
                    onClick = { NewWrap.press(ctx, g) },
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(0.85f).fillMaxHeight().padding(top = FocusRoom, bottom = 22.dp, end = 8.dp).clip(RoundedCornerShape(24.dp)).background(Palette.Card.copy(alpha = 0.7f))) {
            val g = focusedGame
            if (g != null) {
                AnimatedContent(g, transitionSpec = { fadeIn(Motion.fade(240)) togetherWith fadeOut(Motion.fade(140)) }, label = "list-preview") { game -> ListGamePreview(game) }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Pip(90.dp) }
            }
        }
    }
}

/** The highlighted game beside a list: its wide picture, its name and the start of its story. */
@Composable
private fun ListGamePreview(game: Game) {
    val present = NewWrap.hides(game)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(0.55f), contentAlignment = Alignment.Center) {
            // Read while the paper comes off, unseen, so it is there as the present makes way.
            val opening = NewWrap.openingOf(game.key)
            if (!present || opening != null) HeroArt(game, Modifier.fillMaxSize().graphicsLayer { alpha = if (present) GiftMotion.behind(opening?.ms ?: 0f) else 1f }.heroFade())
            // The paper comes off this one with its row's, and the game's picture is there as it does.
            if (present) Box(Modifier.fillMaxHeight(0.74f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))) { WrapOver(game) }
        }
        Column(Modifier.fillMaxWidth().weight(0.45f).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(nameOf(game), style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            storyLine(game.said.description)?.takeUnless { present }?.let {
                Spacer(Modifier.height(4.dp))
                ClippedStory(
                    it, MaterialTheme.typography.bodyMedium.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), Palette.Muted,
                    Modifier.weight(1f, fill = false), game = game, lines = 4,
                )
            }
        }
    }
}

/**
 * A folder of the icon grid as a list: a row for each thing in it, under a heading for each folder inside when there
 * are several, and the highlighted one beside the list (a game as in a system's list, anything else by its tile).
 */
@Composable
internal fun FolderListView(
    route: String, sections: List<ShelfSection>, target: String?,
    onFocus: (GridItem) -> Unit, onOpen: (GridItem) -> Unit, onLong: (GridItem) -> Unit,
) {
    val items = remember(sections) { sections.flatMap { it.items } }
    val headed = sections.size > 1
    // Where each thing stands among the list's rows, headings counted.
    val rowOf = remember(sections, headed) {
        HashMap<String, Int>().also { m -> var n = 0; for (s in sections) { if (headed) n++; for (i in s.items) m[i.key] = n++ } }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (rowOf[target] ?: 0).let { if (headed && it == 1) 0 else it })
    KeepInView(listState, Nav.focusTick.let { rowOf[FocusMemory.get(route)] ?: -1 })
    var shown by remember(route) { mutableStateOf(items.firstOrNull { it.key == target } ?: items.firstOrNull()) }
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        LazyColumn(
            Modifier.weight(1.15f).fillMaxHeight().fadingEdges(listState),
            state = listState,
            contentPadding = PaddingValues(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in sections) {
                if (headed) item(key = "head:" + s.key, contentType = "head") {
                    Text(s.title, Modifier.padding(start = 6.dp, top = 6.dp), style = MaterialTheme.typography.labelLarge, color = s.color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                items(s.items, key = { it.key }, contentType = { "row" }) { i ->
                    val g = i.game
                    val m = g?.said
                    ListRow(
                        nameOf(g, i.title) + if (m?.favorite == true) "  ♥" else "",
                        if (g != null && m != null) listOfNotNull(g.platform.shortName, m.year?.toString(), m.genres.firstOrNull(), m.developer).joinParts() else listOf(i.type, i.detail).filter { it.isNotEmpty() }.joinParts(),
                        m?.takeIf { it.playSeconds > 0 }?.let { formatPlayLong(it.playSeconds) }, i.color,
                        Modifier.remembersFocus(route, i.key, i.key == target),
                        art = { if (g != null) GameArt(g, wraps = true) else Box(Modifier.fillMaxSize().background(i.color.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) { TileArtView(i.art, 36.dp) } },
                        onFocus = { FocusMemory.remember(route, i.key); shown = i; onFocus(i) },
                        onLong = { onLong(i) },
                        onClick = { onOpen(i) },
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(0.85f).fillMaxHeight().padding(top = FocusRoom, bottom = 22.dp, end = 8.dp).clip(RoundedCornerShape(24.dp)).background(Palette.Card.copy(alpha = 0.7f))) {
            AnimatedContent(shown, transitionSpec = { fadeIn(Motion.fade(240)) togetherWith fadeOut(Motion.fade(140)) }, label = "folder-list-preview") { i ->
                val g = i?.game
                when {
                    g != null -> ListGamePreview(g)
                    i != null -> Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        TileArtView(i.art, 96.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(i.title, style = MaterialTheme.typography.titleLarge.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        val line = i.blurb.ifEmpty { listOf(i.type, i.detail).filter { it.isNotEmpty() }.joinParts() }
                        if (line.isNotEmpty()) Text(line, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Pip(90.dp) }
                }
            }
        }
    }
}

/** A system or collection as a coverflow of box art. */
@Composable
fun GameCarouselView(routeKey: String, folders: List<GroupItem>, games: List<Game>) {
    val ctx = LocalContext.current
    val items = remember(folders, games, Lang.revision.intValue) {
        folders.map { f ->
            FlowItem(f.key, f.title, Tx.p(if (f.hidden) R.plurals.home_games_count_hidden else R.plurals.home_games_count, f.games.size), f.color, Selected.Group(f.title, f.subtitle, f.games, f.color, f.target), games = f.games) { openFolder(f.route) }
        } + games.map { g ->
            FlowItem(
                g.key, g.title, g.platform.shortName,
                Palette.forName(g.platform.id), Selected.GameItem(g), game = g,
            ) { NewWrap.press(ctx, g) }
        }
    }
    val portrait = Store.settings.look.cardShape == "portrait"
    Column(Modifier.fillMaxSize()) {
        Coverflow(routeKey, items, if (portrait) 150.dp else 200.dp, if (portrait) 214.dp else 200.dp, Modifier.fillMaxWidth().weight(1f))
        val sel = io.github.zahakj.tandem.Selection.current
        val shown = items.firstOrNull { it.selected == sel } ?: items.firstOrNull()
        // Read as it is shown: a present opened here says the rest from then on, and the list stays as it is.
        val facts = shown?.game?.let { g -> val m = g.said; listOfNotNull(g.platform.shortName, m.year?.toString(), m.genres.firstOrNull()).joinParts() }
        if (shown != null) FlowCaption(nameOf(shown.game, shown.title), facts ?: shown.subtitle, shown.color)
        Spacer(Modifier.height(24.dp))
    }
}

// --- Dock ---------------------------------------------------------------------------------------------------

/** The dock's icon shape from Appearance. */
val dockIconShape: Shape
    get() = dockShapeOf(Store.settings.look.dockIconShape)

val DockStyles: List<Pair<String, String>>
    get() = listOf(
        "bar" to Tx.s(R.string.home_dock_style_bar), "shelf" to Tx.s(R.string.home_dock_style_shelf), "minimal" to Tx.s(R.string.home_dock_style_minimal),
    )

/** The room between the dock's ground and its apps' boxes, all round. */
private val DockInset = 8.dp

/**
 * The apps dock for the grid, carousel, list and console layouts. Styled from Appearance: a floating bar, a
 * full-width shelf, or bare icons; with or without a background; and optionally hidden until you move into it.
 * [side]: what it leaves free at each end.
 */
@Composable
fun DockBar(inList: Boolean = false, side: androidx.compose.ui.unit.Dp = 22.dp) {
    val ctx = LocalContext.current
    if (!HomeStore.settings.showDock) return
    val look = Store.settings.look
    val resumes = (ctx as? MainActivity)?.resumeCount?.intValue ?: 0
    // Eight apps plus All apps fill the top screen; more would run off its edge.
    val dock = remember(HomeStore.settings.dock, resumes, look.dockCount) { Dock.pinned(ctx).take(look.dockCount.coerceIn(1, 8)) }
    PrefetchAppLooks(dock)
    val route = Route.Home.key
    var inside by remember { mutableStateOf(false) }
    // The app with the highlight, by its place in the dock (All apps is the last), or -1.
    var lit by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    // The Studio shows the dock whole while it is the part chosen there, or one of its options is held.
    val hidden = look.dockAutoHide && !inside && !inList && !Studio.dockLit
    val iconSize by animateDpAsState(if (hidden) 22.dp else 44.dp, Motion.move(), label = "dock-size")
    val labels = look.dockStyle != "minimal" && !hidden
    val background = look.dockBackground && look.dockStyle != "minimal"
    // Concentric with the apps' own tinted boxes (16 dp corners, DockInset in from the edge): a pill's round ends cut
    // through the first and last app's box.
    val shape = RoundedCornerShape(16.dp + DockInset)
    // Rounded keeps its look at every size: a fixed corner makes a small icon a circle.
    val iconShape = if (look.dockIconShape == "circle" || look.dockIconShape == "square") dockIconShape else RoundedCornerShape(32)
    val outer = Modifier.quietInSetup().fillMaxWidth().padding(horizontal = if (inList) 0.dp else side, vertical = 8.dp)
    val align = if (look.dockStyle == "shelf" || inList) Alignment.CenterStart else Alignment.Center
    // [fit]: the icon size for one line without names, where the apps don't fit the width with them; else each name has [room].
    val line: @Composable (androidx.compose.ui.unit.Dp?, androidx.compose.ui.unit.Dp) -> Unit = { fit, room ->
        val size = if (fit == null) iconSize else minOf(fit, iconSize)
        val named = labels && fit == null
        val side = if (fit == null) 8.dp else DockFit.SIDE.dp
        // Names that don't fit the line: the highlighted app alone has its name, in a line of its own under the apps.
        val caption = labels && fit != null
        val ground =
            Modifier
                .then(if (look.dockStyle == "shelf" || inList) Modifier.fillMaxWidth() else Modifier)
                .studioAnchor("dock")
                // A background in the dock's shape, not a clip: a highlighted app grows, lifts and glows past the
                // bar's edge, and a clip would cut that off.
                .then(if (background) Modifier.background(Palette.Card.copy(alpha = if (look.material == "outlined") 0.35f else 0.72f), shape) else Modifier)
                .onFocusChanged { inside = it.hasFocus }
                .focusRow()
                .graphicsLayer { alpha = if (hidden) 0.55f else 1f }
                .padding(DockInset)
                .testTag(DOCK_TAG)
        val tiles: @Composable () -> Unit = {
            // Each its own: moved along from its menu, an app takes its highlight and its place with it.
            dock.forEachIndexed { at, pkg -> androidx.compose.runtime.key(pkg) {
                FocusCard(
                    Modifier.testTag(DOCK_APP_TAG).remembersFocus(route, "app:$pkg", false).onFocusChanged { if (it.isFocused) lit = at else if (lit == at) lit = -1; if (!it.isFocused && Panels.focusedApp == pkg) Panels.focusedApp = null },
                    glow = Palette.Sky, shape = RoundedCornerShape(16.dp),
                    onFocus = { FocusMemory.remember(route, "app:$pkg"); Panels.focusedApp = pkg; io.github.zahakj.tandem.Selection.current = Selected.App(pkg) },
                    entry = true,
                    onClick = { Dock.open(ctx, pkg) },
                ) {
                    Column(Modifier.padding(horizontal = side, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(pkg, Modifier.size(size).clip(iconShape))
                        AnimatedVisibility(named) {
                            DockTileName(io.github.zahakj.tandem.RunningGames.appLabel(ctx, pkg), room)
                        }
                    }
                }
            } }
            val last = dock.size
            FocusCard(
                Modifier.testTag(DOCK_APP_TAG).remembersFocus(route, "app:*", false).onFocusChanged { if (it.isFocused) lit = last else if (lit == last) lit = -1 }, glow = Palette.Sky, shape = RoundedCornerShape(16.dp),
                onFocus = { FocusMemory.remember(route, "app:*"); Panels.focusedApp = null; io.github.zahakj.tandem.Selection.current = Selected.App(Dock.ALL_APPS) },
                onClick = { Panels.openApps() },
            ) {
                Column(Modifier.padding(horizontal = side, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AllAppsIcon(Modifier.size(size).clip(iconShape))
                    AnimatedVisibility(named) {
                        DockTileName(Tx.s(R.string.home_dock_all_apps), room)
                    }
                }
            }
        }
        if (caption) Column(ground) {
            DockLine(true, Modifier.fillMaxWidth(), tiles)
            // In the Studio nothing in the dock has the highlight: the first app shows how a name stands.
            val at = if (lit >= 0) lit else if (Studio.dockLit && !inside) 0 else -1
            DockName(dock.map { io.github.zahakj.tandem.RunningGames.appLabel(ctx, it) } + Tx.s(R.string.home_dock_all_apps), at, size, side)
        } else DockLine(inList, ground, tiles)
    }
    // The list's column, or the screen's width: a small screen has no room for eight apps with their names either.
    val text = androidx.compose.ui.platform.LocalDensity.current.fontScale
    androidx.compose.foundation.layout.BoxWithConstraints(outer, contentAlignment = align) {
        // By the setting, not by [labels]: a dock that hides away keeps its line while its names come and go.
        val names = look.dockStyle != "minimal"
        line(DockFit.icon(maxWidth.value, dock.size + 1, names, text)?.dp, DockFit.name(text).dp)
    }
}

/**
 * A dock tile's name under it in [room], a little smaller before it is ever cut: with large text down to the size it
 * may have without. A line is as high for a smaller name, so the tiles are of one height.
 */
@Composable
private fun DockTileName(name: String, room: androidx.compose.ui.unit.Dp) =
    Box(Modifier.width(room).padding(top = 3.dp).height(dockNameLine()), contentAlignment = Alignment.Center) {
        FitText(name, MaterialTheme.typography.labelSmall, minScale = 0.75f / androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f))
    }

/** The height of a name's line in the dock, at the text size in use. */
@Composable
private fun dockNameLine(): androidx.compose.ui.unit.Dp = with(androidx.compose.ui.platform.LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }

/**
 * The name of the app at [at] in a line of its own under the dock's tiles (an [icon] with [side] each way, in the
 * middle of the line as the tiles are): centred under its tile,
 * kept inside the dock at both ends, cut short only when it is wider than the dock. The line is there with or without
 * a name, so nothing moves; a name gives way to the next as the highlight does.
 */
@Composable
private fun DockName(names: List<String>, at: Int, icon: androidx.compose.ui.unit.Dp, side: androidx.compose.ui.unit.Dp) {
    androidx.compose.animation.Crossfade(at, Modifier.fillMaxWidth().height(dockNameLine()), animationSpec = Motion.focus(), label = "dock-name") { i ->
        val name = names.getOrNull(i)
        if (name != null) Text(
            name,
            Modifier.layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                // In whole pixels, as the tiles themselves are laid out.
                val tile = icon.roundToPx() + side.roundToPx() * 2
                val gap = DockFit.GAP.dp.roundToPx()
                val row = names.size * tile + (names.size - 1) * gap
                val centre = (c.maxWidth - row).coerceAtLeast(0) / 2 + (tile + gap) * i + tile / 2
                layout(c.maxWidth, p.height) { p.placeRelative((centre - p.width / 2).coerceIn(0, (c.maxWidth - p.width).coerceAtLeast(0)), 0) }
            },
            // Read in the name's own direction: one longer than the dock is cut at its end, not at its start.
            style = MaterialTheme.typography.labelSmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The dock in a list's column. Apps that don't fit it in one line as they are (with their names, 44 dp icons) stand in
 * one line of smaller icons, with the highlighted one's name under them: a second line took a game's row from the list.
 */
internal const val DOCK_TAG = "dock"
internal const val DOCK_APP_TAG = "dock-app"

internal object DockFit {
    const val SIDE = 6
    const val GAP = 8
    private const val NAME = 60
    private const val INSET = 8

    /** How long [tiles] are in one line as they are, in dp. */
    fun whole(tiles: Int, named: Boolean, text: Float = 1f): Float = tiles * ((if (named) name(text) else 44f) + 16) + (tiles - 1) * GAP + INSET * 2

    /** The icon size in dp for [tiles] in one line of [width] dp, or null when they fit as they are, their names at the [text] size. */
    fun icon(width: Float, tiles: Int, named: Boolean, text: Float = 1f): Float? {
        val whole = whole(tiles, named, text)
        if (tiles <= 0 || whole <= width) return null
        // A dp less than the sum allows: each part comes to whole pixels on its own, and a line a pixel too long wraps.
        return (kotlin.math.floor((width - INSET * 2 - (tiles - 1) * GAP) / tiles - SIDE * 2) - 1f).coerceIn(22f, 44f)
    }

    /** The room in dp for each app's name: more with larger [text], so no name is cut that isn't without it. */
    fun name(text: Float): Float = NAME * text.coerceAtLeast(1f)
}

/**
 * The dock's apps in a line. At the end of a list the line is as wide as the list's column: apps that don't fit go on
 * to a second line, so each one the dock holds is there to see and to reach.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DockLine(wraps: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    // In the list's column the apps stand in the middle of their bar: the same room before the first as after the last.
    if (wraps) androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(DockFit.GAP.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

/** The sections of a home made of [entries], in their order, each keyed by its first entry (for [GroupStrip]). */
internal fun homeSections(entries: List<HomeEntry>, rows: List<RowSpec> = emptyList()): List<StripGroup> = entries.filter { !it.key.startsWith("empty:") }
    .distinctBy { GroupPaging.section(it.key) }
    .map { e ->
        val id = GroupPaging.section(e.key)
        val own = rows.firstOrNull { it.id == id && it.own }
        StripGroup(e.key, own?.let(OwnRows::title) ?: sectionName(id), own?.let(OwnRows::color) ?: sectionColor(id))
    }

/** Tandem's own rows as [Look.homeSections][io.github.zahakj.tandem.data.Look.homeSections] has them, for the homes with no rows of the player's own. */
private fun tandemRows(): List<RowSpec> = Store.settings.look.homeSections.ifEmpty { listOf("systems") }.map { RowSpec(it) }

internal fun sectionName(section: String): String = Tx.s(
    when (section) {
        GroupPaging.CONTINUE -> R.string.look_home_rows_continue
        GroupPaging.SYSTEMS -> R.string.look_home_rows_systems
        GroupPaging.COLLECTIONS -> R.string.look_home_rows_collections
        else -> R.string.home_spotlight_apps
    },
)

internal fun sectionColor(section: String): Color = when (section) {
    GroupPaging.CONTINUE -> Palette.Mint
    GroupPaging.SYSTEMS -> Palette.Lavender
    GroupPaging.COLLECTIONS -> Palette.Peach
    else -> Palette.Sky
}

/**
 * The Console's entries: the home's, with its one Continue card opened out into the library as a console home has it
 * (the one running first, then by last played, never-played games after; Look.consoleRecent caps it, all by default),
 * so the Continue tab is a row of games to pick up, led by the latest. The row is lazy: only the cards on screen compose.
 */
@Composable
private fun consoleEntries(base: List<HomeEntry>): List<HomeEntry> {
    val ctx = LocalContext.current
    val lead = base.firstOrNull { it.key == CONTINUE_ENTRY } ?: return base
    val limit = Store.settings.look.consoleRecent
    val bottom = LocalScreenSlot.current == ScreenSlot.Bottom
    return fromLibrary(base, bottom, limit, Lang.revision.intValue, carry = ::carriedEntries) {
        val recent = io.github.zahakj.tandem.Collections.byLastPlayed()
        val first = lead.game
        val games = (listOfNotNull(first) + recent).distinctBy { it.key }.filter { io.github.zahakj.tandem.Privacy.canShow(it) }
            .let { if (limit > 0) it.take(limit) else it }
        val opened = games.mapIndexed { i, g ->
            val lib = Libraries.of(g)
            if (i == 0) lead.copy(key = "c:${g.key}")
            else HomeEntry(
                "c:${g.key}", g.title, g.platform.name, "▶", Palette.Mint, listOf(g), lib?.keyArt(g, bottom),
                Selected.GameItem(g), game = g,
            ) { NewWrap.press(ctx, g) }
        }
        base.flatMap { if (it.key == CONTINUE_ENTRY) opened else listOf(it) }
    }
}
