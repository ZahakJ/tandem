package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.R
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.slideInVertically
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameCollection
import io.github.zahakj.tandem.GroupTarget
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.HiddenFolders
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.data.BarTiles
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.FolderSort
import io.github.zahakj.tandem.data.FolderViews
import io.github.zahakj.tandem.data.GridShown
import io.github.zahakj.tandem.data.GridSlots
import io.github.zahakj.tandem.data.GridTree
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/*
 * The icon grid home ("grid" layout), in the spirit of the 3DS HOME menu: every system, collection,
 * folder, app and pinned game as a same-size square icon on one dense grid that scrolls sideways (or a page at a time,
 * or up and down), a floating pill dock of apps, and the highlighted item shown big on the other screen
 * (Spotlight.kt). X swaps the two screens. Y opens the tile menu: move tiles with the D-pad, make folders, add and
 * remove things. The arrangement lives in IconGridStore.
 */

/** What kind of thing a tile is. */
enum class TileKind { System, Collection, Genres, Genre, App, Game, Folder, AllApps, Now, BuiltIn, Empty, Widget }

/** One icon on the grid. */
class GridItem(
    val key: String,
    val kind: TileKind,
    val title: String,
    /** "System", "Folder", "App"... shown under the name on the other screen. */
    val type: String,
    /** "42 games", "3 items"; may be empty. */
    val detail: String,
    val color: Color,
    val art: TileArt,
    val games: List<Game>,
    val selected: Selected,
    /** Shows on the home grid unless the user hid it (systems and collections). */
    val default: Boolean,
    val open: () -> Unit,
    val game: Game? = null,
    val pkg: String? = null,
    val platformId: String? = null,
    val folderId: String? = null,
    val collectionId: String? = null,
    /** A line about it for the other screen ("Games you've hearted"). */
    val blurb: String = "",
    val builtIn: BuiltInApp? = null,
    /** A folder's smart-folder art names in the icon pack (FolderArtNames), for its hero and logo on the other screen. */
    val packNames: List<String> = emptyList(),
    /** A hidden system or folder, showing while hidden games are revealed: dimmed, with the hidden mark. */
    val hidden: Boolean = false,
    /** Its designed look (FolderLooks.kt), when it has one; [plain] is the tile before it was applied. */
    val style: io.github.zahakj.tandem.data.FolderStyle? = null,
    val plain: GridItem? = null,
    /** A widget on the grid: its id in WidgetStore (see GridWidgets). */
    val widgetId: String? = null,
) {
    /** Whether [o] shows and does the same ([open] goes by the rest). */
    fun same(o: GridItem): Boolean = key == o.key && kind == o.kind && title == o.title && type == o.type && detail == o.detail && color == o.color && art == o.art &&
        games == o.games && selected == o.selected && default == o.default && game == o.game && pkg == o.pkg && platformId == o.platformId && folderId == o.folderId &&
        collectionId == o.collectionId && blurb == o.blurb && builtIn === o.builtIn && packNames == o.packNames && hidden == o.hidden && style == o.style &&
        (plain === o.plain || plain != null && o.plain != null && plain.same(o.plain)) && widgetId == o.widgetId
}

/** What the other screen shows of a tile the held D-pad passes. */
internal fun GridItem.passing() = if (key == EmptySpotItem.key) Selection.Passing(title, "", null, color) else Selection.Passing(NewWrap.name(game, title), type, art, color)

/** Tile menu target: [key] on the home grid ([folder] null) or inside a folder. */
data class TileMenuTarget(val key: String, val folder: String?)

/**
 * A tile being moved with the D-pad: the slots it is moving in (with gaps), and those slots before the move (for
 * Cancel). [carried]: Y let go of the D-pad, so it can be pasted on an empty spot anywhere (see GridSpots.kt).
 */
class MovingTile(val key: String, val folder: String?, val order: SnapshotStateList<String>, val original: List<String>) {
    var carried by mutableStateOf(false)
    /**
     * The slots the D-pad swaps in ([original], or as a resize left them) and the cell it has reached: [order] is
     * [base] with the tile swapped into [cursor] (GridSlots.swapInto), so whatever it passes keeps its place.
     */
    var base: List<String> = original
    var cursor = -1
    /** The lanes [base] is laid out in: the grid can change its rows while a tile is up (the strip makes room). */
    var lanes = 0
    /** Lifted by holding A: letting go of A drops it once it has moved (a release right after the lift keeps it up). */
    var heldA = false
    /** The item the D-pad rests it on ([base]'s at the cursor), what a rest there arms (GridDrop) and the ring. */
    var dwellKey: String? = null
    var dwellAct by mutableStateOf<io.github.zahakj.tandem.data.GridDrop.Action?>(null)
    var dwellSince = 0L
    var dwell by androidx.compose.runtime.mutableFloatStateOf(0f)
    var armed by mutableStateOf(false)
    /** A widget resized while moving (Y): its new size, saved when it is dropped. */
    var span by mutableStateOf<io.github.zahakj.tandem.data.GridSpan?>(null)
}

object IconGrid {
    /** Tiles whose Y opens their edit screen at once: their lift would hold only Open and Edit. */
    private val STRAIGHT_TO_EDIT = setOf(TileKind.System, TileKind.Collection, TileKind.Genres, TileKind.Genre, TileKind.Folder)

    /** The icon grid is the home layout. */
    val enabled: Boolean get() = Store.settings.look.homeLayout == "grid"

    /** How many icon grid homes are composed now (on either screen). */
    var composed by androidx.compose.runtime.mutableIntStateOf(0)
        internal set

    /** The icon grid is what Home shows: the chosen layout, or a grid on screen right now. */
    val isHome: Boolean get() = enabled || composed > 0

    /** The one-row view on screen now (OneRow.kt), or null. */
    internal var row: RowGlide? = null

    /** The grid's screen is clearly wider than high. */
    internal var wide: Boolean? = null

    /** The room one row has on its screen, as last laid out: which choices fit there (OneRowSettings.kt). */
    internal var rowRoom by mutableStateOf<Pair<Dp, Dp>?>(null)

    /**
     * What the one-row view tells about: the highlighted tile as it is now (its words follow the language and the
     * library), or what is highlighted beside the tiles: the game on the Continue card, an app in the dock. While nothing
     * has been highlighted yet (a start), it is the one that is about to be ([card]: the game on that card), and nothing when
     * that one has nothing to tell; the first tile only when none is known.
     */
    internal fun told(items: List<GridItem>, ctx: Context, card: Game? = null): GridItem? {
        val s = spot
        if (s != null) return if (s.kind == TileKind.Empty) s else items.firstOrNull { it.key == s.key } ?: s
        val on = Selection.page
        if (on is Selected.App) return docked(dockApp ?: on.pkg, ctx)
        if (on is Selected.GameItem) return carded(on.game)
        val k = FocusMemory.due(Route.Home.key) ?: return items.firstOrNull()
        return items.firstOrNull { it.key == k } ?: when {
            k.startsWith("app:") -> docked(k.removePrefix("app:"), ctx)
            k == HomeExtras.RESUME -> card?.let(::carded)
            k.startsWith("recent:") -> Libraries.byKey(k.removePrefix("recent:"))?.takeIf { Privacy.canShow(it) }?.let(::carded)
            else -> null
        }
    }

    /** What the banner and the details over the other grids tell about: as [told], but the first tile for the dock and for what is in a folder. */
    internal fun toldOver(items: List<GridItem>, ctx: Context, card: Game?): GridItem? {
        val t = told(items, ctx, card) ?: return null
        return if (t.key.startsWith(DOCKED) || spot != null && t.kind != TileKind.Empty && items.none { it.key == t.key }) items.firstOrNull() else t
    }

    /** A game highlighted beside the tiles, on the Continue card or in the strip of recent ones. */
    private fun carded(g: Game): GridItem {
        return GridItem(
            "card:" + g.key, TileKind.Game, g.title, Tx.s(R.string.home_spot_game), g.platform.name, SystemColors.of(g.platform.id), TileArt.GameBox(g), listOf(g),
            io.github.zahakj.tandem.Selected.GameItem(g), default = false, open = {}, game = g,
        )
    }

    /** The dock's app that is or was last highlighted: All apps' own list highlights apps too, and is not the dock. */
    internal val dockApp: String? get() = lastDock?.removePrefix("app:")

    /** The highlight is beside the tiles, in the dock or in a list opened from it. */
    internal val inDock: Boolean get() = spot == null && Selection.page is Selected.App

    /** What the key of an app told about in the dock begins with ([told]). */
    internal const val DOCKED = "dock:"

    /** An app in the dock, All apps or one of Tandem's own, as the row under the icons tells about it. */
    private fun docked(pkg: String, ctx: Context): GridItem {
        val own = Dock.builtIn(pkg)
        val all = pkg == Dock.ALL_APPS
        return GridItem(
            DOCKED + pkg, if (own != null) TileKind.BuiltIn else if (all) TileKind.AllApps else TileKind.App,
            if (all) Tx.s(R.string.grid_all_apps) else own?.title ?: AppLabels.of(ctx, pkg), if (all) "" else Tx.s(if (own != null) R.string.grid_type_tandem_app else R.string.grid_type_app), "",
            appTint(pkg), TileArt.App(pkg), emptyList(), Selected.App(pkg), default = false, open = { if (all) Panels.openApps() else Dock.open(ctx, pkg) }, builtIn = own,
        )
    }

    /** The tile shown on the other screen: the last grid tile that had focus (see [Spotlight]). */
    var spot by mutableStateOf<GridItem?>(null)
    /** The rows change (L1 / R1) and the icons are still far from their new places. */
    var zooming by mutableStateOf(false)
    var menu by mutableStateOf<TileMenuTarget?>(null)
    /** The tile menu's second page: picking a folder. */
    var choosingFolder by mutableStateOf(false)
    /** Which page [choosingFolder] shows: "move", "add" (Also add to folder), "delete" or "sort". */
    var folderPage by mutableStateOf<String?>(null)
    private var folderOpen by mutableStateOf<String?>(null)

    /** A folder is open and the grid is there to show it: one left open while another layout is tried stands nowhere. */
    val folderStands: Boolean get() = folderOpen != null && Store.settings.look.homeLayout == "grid"

    var openFolder: String?
        get() = folderOpen
        set(value) {
            if ((value != null) != (folderOpen != null)) {
                // Carried out of it, the tile picked up stays the one highlighted.
                if (moving != null) Selection.leaveBeneath()
                Selection.popup("grid-folder", value != null)
            }
            folderOpen = value
        }
    var adding by mutableStateOf(false)
    var moving by mutableStateOf<MovingTile?>(null)
    /** The size and corner the highlighted tile is drawn at, so its lifted copy in the Y menu is the same picture. */
    internal var liftTile: Dp = 84.dp
    internal var liftCorner: Dp = 16.dp
    /** Tiles marked for a bulk action (GridSelect.kt), on the home grid or in one folder. */
    var selecting by mutableStateOf<GridSelection?>(null)
    /**
     * What the tile menu needs, handed over from the grid (it is composed elsewhere, see [IconGridMenuHost]). State,
     * set after the grid composes: the grid is laid out (and composed) after the menu host, so a plain field read
     * there was still empty on a fresh start and the host never looked again, leaving every Y and Add here menu dead.
     */
    var menuData by mutableStateOf<Pair<GridCatalog, List<String>>?>(null)
        internal set
    /** Add to home shows only one kind of thing ("system", "collection", "app", "tandem"); null: everything. */
    var addFilter by mutableStateOf<String?>(null)
    /** The game picker (Add here › Game…) is open, for this spot. */
    var pickingGames by mutableStateOf<SlotTarget?>(null)
    /** The grid scrolls up and down: its lanes are columns, not rows. */
    val vertical: Boolean get() = Store.settings.look.gridScroll == "vertical"
    /** The home tile a folder popup was opened from, so the popup grows out of it and shrinks back into it. */
    var openedFrom: String? = null
    /** The home grid and the open folder as they show now, for edits made from menus (see GridSpots.kt). */
    var home: io.github.zahakj.tandem.data.GridShown? = null
    var folderShown: io.github.zahakj.tandem.data.GridShown? = null
    /** The home tile the D-pad left the grid from (Down into the dock): Up from the dock goes back to it. */
    var leftFrom: String? = null
    /** The dock's icons in order, and the one last highlighted: where the D-pad goes when it leaves the grid's edge towards the dock. */
    var dockKeys: List<String> = emptyList()
    var lastDock: String? = null
    /** The tiles on the home grid now (not its empty spots, the dock or the strip), for holding Y ([gridCanGrab]). */
    internal var homeTiles: Set<String> = emptySet()
    /** Add to home puts what is picked in this slot (an empty spot's "Add to this spot…"); null: after the last tile. */
    var addAt: SlotTarget? = null
    /** Where a widget added with no spot starts looking for room on the home grid (a tile’s Add a widget here: just after it). */
    var addFrom = 0

    /** Focus routes for the folder panel and the add panel. */
    fun folderRoute(id: String) = "gridfolder:$id"
    const val ADD_ROUTE = "gridadd"
    const val MENU_ROUTE = "gridmenu"

    /** A system, list or folder tile's lift would only offer Open (which A does) and Edit: Y goes straight to Edit. */
    internal fun straightToEdit(key: String, folder: String?): Boolean =
        !isGapKey(key) && !GridSelect.on(folder) && menuData?.first?.item(key)?.let { it.kind in STRAIGHT_TO_EDIT } == true

    /** Opens the tile menu for [key]. */
    fun openMenu(key: String, folder: String?) {
        if (straightToEdit(key, folder)) {
            TileEditor.open(key, folder)
            return
        }
        FocusMemory.forget(MENU_ROUTE)
        choosingFolder = false
        folderPage = null
        menu = TileMenuTarget(key, folder)
    }

    fun closeMenu() { menu = null; choosingFolder = false; folderPage = null; Nav.focusTick++ }

    /** Opens page [page] of the tile menu ("move", "add", "delete", "sort"). */
    fun menuPage(page: String) { FocusMemory.forget(MENU_ROUTE + ":page"); folderPage = page; choosingFolder = true }

    /** A tile and the gap between tiles as the home grid draws them now, for fitting an Android widget's size to cells. */
    internal var tileDp: Dp = 96.dp
    internal var gapDp: Dp = 10.dp
    /** The grid is on the bottom screen (screens swapped). */
    internal var onBottom by mutableStateOf(false)
    /** Lines (columns of a sideways grid, rows of an up-and-down one) on one screen of the home grid. */
    internal var screenLines = 4

    /**
     * L1 ([by] -1) or R1 (1) tapped on the grid: bigger or smaller icons where the highlight is. A tap only: pressed
     * with other buttons (L1 + R1 + Select) the shoulder is part of a chord and never arrives here (Chords.kt).
     */
    fun zoomTap(by: Int) {
        val folder = openFolder.takeIf { folderStands }
        when {
            folder != null -> zoomFolder(folder, by)
            FolderPopup.route != null -> zoomGames(by)
            else -> zoom(by)
        }
    }

    /** How many tiles across an open folder fits on its own (its size before any L1 / R1). */
    internal var folderAutoAcross = 7
    /** And how many of the smallest ([GridScale.LEAST]). */
    internal var folderMost = 12

    /** L1 / R1 in a folder: bigger tiles, fewer across (L1), or smaller, more across (R1); kept per folder. */
    fun zoomFolder(id: String, by: Int) {
        val f = IconGridStore.folder(id) ?: return
        val now = f.across.takeIf { it > 0 } ?: folderAutoAcross
        val next = now + by
        if (next !in 3..maxOf(folderMost, now)) return end(by)
        IconGridStore.setFolderAcross(id, if (next == folderAutoAcross) 0 else next)
        Sounds.page()
        Toasts.show(Tx.s(R.string.grid_zoom_folder, f.name, next), zoom = true)
    }

    /** L1 / R1 in a system or collection opened from the grid: bigger or smaller game cards, one column fewer or more. */
    fun zoomGames(by: Int) {
        val now = Grid.shownColumns(Store.settings.look.gridSize)
        val next = now + by
        if (next !in Grid.zoomRange(now)) return end(by)
        zooms++
        Store.updateSettings { it.copy(look = it.look.copy(gridSize = Grid.sized(next))) }
        Sounds.page()
        Toasts.show(Tx.s(R.string.grid_zoom_games, Tx.p(R.plurals.home_grid_size_columns, next)), zoom = true)
    }

    /** L1 / R1: one row fewer of bigger icons or one more of smaller ones (columns, up and down), like the 3DS HOME menu's zoom. */
    fun zoom(by: Int) {
        val look = Store.allSettings.look
        val next = GridScale.now(look) + by
        if (next !in GridScale.range(look)) return end(by)
        zooms++
        Store.updateSettings { it.copy(look = GridScale.with(it.look, next)) }
        Sounds.page()
        Toasts.show(if (GridScale.vertical(look)) Tx.s(R.string.grid_zoom_icons, GridScale.name(look, next)) else Tx.p(R.plurals.grid_zoom_rows, next), zoom = true)
    }

    /** The icons get no bigger, or no smaller: a sound and a small give, never silence; once for a button that stays held. */
    private fun end(by: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        val again = Buttons.repeat && now - endedAt < io.github.zahakj.tandem.ChordEngine.REPEAT_EVERY_MS * 2
        endedAt = now
        if (again) return
        Sounds.error()
        Feel.page()
        nudged = nudged.first + 1 to by
    }

    private var endedAt = 0L

    /** Counts the steps, for what waits until the tiles are at rest ([CatalogSource]). */
    internal var zooms by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** Counts the presses past the scale's ends, with the way of the last one ([zoomNudge]). */
    internal var nudged by mutableStateOf(0 to 0)
}

// --- What the tiles are ---------------------------------------------------------------------------------------

private val FolderColors = listOf(0xFF5B8DEF, 0xFF8B6CEF, 0xFF43BE86, 0xFFF29A4A, 0xFFEC6C98, 0xFF35B3C6, 0xFFE0B23A)

fun folderColor(i: Int): Color = Color(FolderColors[abs(i) % FolderColors.size])

internal val AllAppsColor = Color(0xFF7F8BB0)

/** The status collections: addable to the grid, never there by default. */
private val StatusCollections = setOf(Collections.PLAYING, Collections.BACKLOG, Collections.BEATEN)

/** Whether [id] is a status's collection, one of the player's own included. */
private fun isStatusCollection(id: String): Boolean = id in StatusCollections || id.startsWith(io.github.zahakj.tandem.data.OwnStatus.PREFIX)

/** Each collection's own colour and drawn icon, so no two collections ever look alike (TandemIcons.kt). */
private val CollectionLooks: Map<String, Pair<TIcon, Long>> = mapOf(
    io.github.zahakj.tandem.ThisWeek.ID to (TIcon.Week to 0xFF9A6BEB),
    "fav" to (TIcon.Heart to 0xFFEC5B8C),
    "most" to (TIcon.Flame to 0xFFF26A3D),
    "added" to (TIcon.NewBox to 0xFF4AA8E8),
    "continue" to (TIcon.Rewind to 0xFF35B9A0),
    "unplayed" to (TIcon.Sprout to 0xFF76BE4A),
    Collections.PLAYING to (TIcon.Controller to 0xFF2FB67C),
    Collections.BACKLOG to (TIcon.Book to 0xFF5B7CF0),
    Collections.BEATEN to (TIcon.Trophy to 0xFFE8B23A),
)

/** What each collection is, for the other screen. */
private val CollectionBlurbs = mapOf(
    io.github.zahakj.tandem.ThisWeek.ID to R.string.week_blurb,
    "fav" to R.string.grid_blurb_fav,
    "most" to R.string.grid_blurb_most,
    "added" to R.string.grid_blurb_added,
    "continue" to R.string.grid_blurb_continue,
    "unplayed" to R.string.grid_blurb_unplayed,
    Collections.PLAYING to R.string.grid_blurb_playing,
    Collections.BACKLOG to R.string.grid_blurb_backlog,
    Collections.BEATEN to R.string.grid_blurb_beaten,
)

/** Hues for single genres, handed out in order so neighbours differ. */
private val GenreHues = listOf(0xFF6C7BEA, 0xFFE9774F, 0xFF3FB58C, 0xFFD45FB4, 0xFFE2AE36, 0xFF3D9FD6, 0xFFA66CE8, 0xFF8BBF3F, 0xFFE95F6A, 0xFF4CC0C0, 0xFFB98A5A, 0xFF7E8FB8)

private val GenresColor = Color(0xFF6C6BEA)

/** What a system's tile says under its number of games: how long they were played, or nothing. */
internal fun systemPlayed(games: List<Game>): String = games.sumOf { it.meta.playSeconds }.let { if (it >= 60) Tx.s(R.string.grid_played_time, formatPlayLong(it)) else "" }

private object AppLabels {
    // Tiles are made in the background too (fromLibrary).
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** The name the user gave the app, else its own label (looked up once). */
    fun of(ctx: Context, pkg: String): String =
        io.github.zahakj.tandem.data.AppPrefs.name(pkg) ?: cache.getOrPut(pkg) { RunningGames.appLabel(ctx, pkg) }
}

/**
 * Everything that can be a tile, looked up by key. Built once per change of the library, its details, the
 * arrangement or the icon pack; tiles are made on first use.
 */
class GridCatalog(private val ctx: Context, libs: List<PlatformLibrary>) {
    private val systems: Map<String, Pair<PlatformLibrary, List<Game>>> = LinkedHashMap<String, Pair<PlatformLibrary, List<Game>>>().apply {
        for (lib in libs) Collections.visible(lib.games).takeIf { it.isNotEmpty() }?.let { put(lib.platform.id, lib to it) }
    }
    private val collections: Map<String, GameCollection> = LinkedHashMap<String, GameCollection>().apply {
        Collections.continuePlaying().takeIf { it.isNotEmpty() }?.let { put("continue", GameCollection("continue", Tx.s(R.string.grid_recently_played), it, Palette.Mint)) }
        for (c in Collections.home()) put(c.id, c)
        // The status collections can be added from Add here, but never show up on the grid by themselves.
        for (c in Collections.byStatus()) if (c.games.isNotEmpty()) put(c.id, c)
    }
    val genres: Map<String, List<Game>> = Collections.genres()
    private val genreIndex: Map<String, Int> = genres.keys.withIndex().associate { (i, k) -> k to i }
    private val games: Map<String, Game> by lazy { Collections.visible(Libraries.games).associateBy { it.key } }
    private val made: MutableMap<String, GridItem?> = java.util.Collections.synchronizedMap(HashMap())

    /** What the order of things inside goes by, in short: the names, the play and what is hidden of the games that show. */
    private val order: Int = systems.values.sumOf { (_, l) -> l.sumOf { g -> g.meta.let { m -> listOf(g.key, g.title, m.lastPlayed, m.playSeconds, m.firstSeen).hashCode() } } }

    /**
     * This catalog in the place of [old], which showed until now: the tiles that did not change are the same ones, so
     * they are not drawn again, and [old] itself stays when nothing did. Called in the background, before this one shows.
     */
    fun after(old: GridCatalog): GridCatalog {
        val were = synchronized(old.made) { HashMap(old.made) }
        var same = old.order == order && old.defaults == defaults && old.own == own && old.systems == systems && old.collections == collections &&
            old.genres == genres && old.genreIndex == genreIndex && old.collectionPictures == collectionPictures
        for ((k, was) in were) {
            val now = item(k)
            if (now === was) continue
            if (now != null && was != null && now.same(was)) made[k] = was else same = false
        }
        return if (same) old else this
    }


    /**
     * Pack pictures for collections, only where each is a picture of its own: packs often reuse one image (the same
     * "play" icon for Most played and Recently played), and two lookalike tiles are worse than a drawn icon.
     */
    private val collectionPictures: Map<String, File> = run {
        val found = collections.keys.mapNotNull { id -> IconPacks.collectionIcon(id)?.let { id to it } }
        val counts = found.groupingBy { IconPacks.fingerprint(it.second) }.eachCount()
        found.filter { counts[IconPacks.fingerprint(it.second)] == 1 }.toMap()
    }

    /** Tiles that show on the home grid unless hidden, in their default order. Recently played is a strip now (L2). */
    val defaults: List<String> = systems.keys.map { "s:$it" } + collections.keys.filter { it != "continue" && !isStatusCollection(it) }.map { "col:$it" } +
        listOfNotNull("genres".takeIf { genres.isNotEmpty() }) + io.github.zahakj.tandem.data.OwnPlaces.homeDefaults(OwnApps.state(ctx)).map { io.github.zahakj.tandem.data.OwnPlaces.key(it) }

    /** Tandem's own apps on the home, in the order of its tiles, for the layouts that aren't a grid (OwnApps.kt). */
    val own: List<String> = OwnApps.home().map { it.key }

    /** The saved slots of the home grid, less Tandem's own tiles that stand elsewhere now ([BarTiles]). */
    fun slots(present: Collection<String>): List<String> = BarTiles.closeUp(IconGridStore.config.order, BuiltInApps.all.map { it.key }.toSet() - present.toSet())

    /** Folders being built now, by each thread for itself: a folder that (in broken data) holds itself shows as missing inside itself. */
    private val inHand = ThreadLocal<HashSet<String>>()
    private val building: HashSet<String> get() = inHand.get() ?: HashSet<String>().also { inHand.set(it) }

    fun item(key: String): GridItem? {
        if (made.containsKey(key)) return made[key]
        if (!building.add(key)) return null
        try {
            return FolderLooks.styled(build(key)?.let(::counted)).also { made[key] = it }
        } finally {
            building.remove(key)
        }
    }

    private fun isSmart(item: GridItem): Boolean = item.folderId?.let { IconGridStore.folder(it)?.smart } == true

    /** [item] with its number of games on it, where one shows ([GameCounts]). */
    private fun counted(item: GridItem): GridItem {
        if (item.kind != TileKind.System && item.kind != TileKind.Folder) return item
        val art = GameCounts.on(item.art, item.kind, isSmart(item), item.games.size)
        if (art == item.art) return item
        return GridItem(
            item.key, item.kind, item.title, item.type, item.detail, item.color, art, item.games, item.selected, item.default, item.open,
            item.game, item.pkg, item.platformId, item.folderId, item.collectionId, item.blurb, item.builtIn, item.packNames, item.hidden,
            item.style, item.plain, item.widgetId,
        )
    }

    /** The tile (made so far) that stands for [s], so the other screen shows it as what it is, not as a folder. */
    fun find(s: Selected): GridItem? = made.values.firstOrNull { it != null && (it.selected === s || it.selected == s) }

    /** Apps that are emulators of some system, so their tiles say "Emulator". */
    private val emulatorPkgs: Set<String> by lazy {
        libs.flatMap { lib -> lib.platform.allPlayers.filter { it.component != io.github.zahakj.tandem.LaunchSpec.ANY_APP }.map { it.packageName } }
            .filter { it.isNotBlank() }.toSet()
    }

    private fun build(key: String): GridItem? {
        val kind = key.substringBefore(':')
        val id = key.substringAfter(':', "")
        return when {
            kind == "s" -> systems[id]?.let { (lib, games) -> system(lib, games) }
            kind == "col" -> collections[id]?.let { collection(it) }
            key == "genres" -> genresTile()
            kind == "genre" -> genres[id]?.let { genre(id, it) }
            kind == "app" -> app(id)
            kind == "game" -> games[id]?.let { game(it, "game:${it.key}", Tx.s(R.string.grid_type_game)) }
            kind == "folder" -> IconGridStore.folder(id)?.takeIf { Privacy.canShowHomeFolder(it) }?.let { folder(it) }
            kind == "tandem" -> BuiltInApps.byId(id)?.let { builtIn(it) }
            kind == "widget" -> widget(id)
            key == "allapps" -> GridItem(
                key, TileKind.AllApps, Tx.s(R.string.grid_all_apps), Tx.s(R.string.grid_type_apps), Tx.s(R.string.grid_all_apps_detail), AllAppsColor,
                TileArt.Tandem(TIcon.AllApps, AllAppsColor), emptyList(),
                Selected.Group(Tx.s(R.string.grid_all_apps), Tx.s(R.string.grid_type_apps), emptyList(), AllAppsColor), default = false, open = { Panels.openApps() },
                blurb = Tx.s(R.string.grid_all_apps_blurb),
            )
            key == "now" -> nowPlaying()?.game?.let { g -> game(g, "now", Tx.s(R.string.grid_type_now_playing)) }
            else -> null
        }
    }

    private fun system(lib: PlatformLibrary, games: List<Game>): GridItem {
        val id = lib.platform.id
        val color = SystemColors.of(id)
        val art = systemTileArt(id, lib.platform.shortName, color)
        return GridItem(
            "s:$id", TileKind.System, lib.platform.name, Tx.s(R.string.grid_type_system), Tx.p(R.plurals.grid_games, games.size), color, art, games,
            Selected.System(lib), default = true, open = { SystemFolders.open(id) }, platformId = id,
            blurb = systemPlayed(games),
            hidden = io.github.zahakj.tandem.HiddenFolders.isHidden(id, null),
        )
    }

    private fun collection(c: GameCollection): GridItem {
        val look = CollectionLooks[c.id]
        val color = look?.second?.let { Color(it) } ?: c.color
        val art = collectionPictures[c.id]?.let { TileArt.Picture(it) } ?: TileArt.Tandem(look?.first ?: TIcon.Star, color)
        return GridItem(
            "col:${c.id}", TileKind.Collection, c.title, Tx.s(R.string.grid_type_collection), Tx.p(R.plurals.grid_games, c.games.size), color, art, c.games,
            Selected.Group(c.title, Tx.p(R.plurals.grid_games, c.games.size), c.games, color, GroupTarget.Collection(c.id)),
            default = c.id != "continue" && !isStatusCollection(c.id), open = { openFolder(Route.Collection(c.id)) }, collectionId = c.id,
            blurb = CollectionBlurbs[c.id]?.let { Tx.s(it) }.orEmpty(),
        )
    }

    private fun genresTile(): GridItem {
        val all = genres.values.flatten().distinct()
        return GridItem(
            "genres", TileKind.Genres, Tx.s(R.string.grid_genres_tile), Tx.s(R.string.grid_type_collection), Tx.p(R.plurals.grid_genres, genres.size), GenresColor,
            TileArt.Tandem(TIcon.Genres, GenresColor),
            all, Selected.Group(Tx.s(R.string.grid_genres_tile), Tx.p(R.plurals.grid_genres, genres.size), all, GenresColor, GroupTarget.Genres),
            default = true, open = { openFolder(Route.Genres) },
            blurb = Tx.list(genres.keys.take(4)) + if (genres.size > 4) "…" else "",
        )
    }

    private fun genre(name: String, games: List<Game>): GridItem {
        val color = Color(GenreHues[(genreIndex[name] ?: 0) % GenreHues.size])
        return GridItem(
            "genre:$name", TileKind.Genre, name, Tx.s(R.string.grid_type_genre), Tx.p(R.plurals.grid_games, games.size), color,
            TileArt.Tandem(genreIcon(name), color), games,
            Selected.Group(name, Tx.p(R.plurals.grid_games, games.size), games, color, GroupTarget.Collection("genre:$name")),
            default = false, open = { openFolder(Route.Collection("genre:$name")) },
            blurb = Tx.s(R.string.grid_genre_blurb, name),
        )
    }

    private fun builtIn(app: BuiltInApp, key: String = app.key): GridItem = GridItem(
        key, TileKind.BuiltIn, app.title, Tx.s(R.string.grid_type_tandem_app), "", app.color, app.art, emptyList(),
        Selected.Group(app.title, app.blurb, emptyList(), app.color), default = key in defaults, open = { app.open(ctx) },
        blurb = app.blurb, builtIn = app,
    )

    private fun app(pkg: String): GridItem? {
        // Tandem's own apps under an app key ("app:tandem:settings", as the dock lists them) are built-in apps.
        if (pkg.startsWith("tandem:")) return Dock.builtIn(pkg)?.let { builtIn(it, "app:$pkg") }
        if (!Dock.launchable(ctx, pkg)) return null
        val label = AppLabels.of(ctx, pkg)
        val color = SystemColors.of("app:$pkg")
        val type = Tx.s(if (pkg in emulatorPkgs) R.string.grid_type_emulator else R.string.grid_type_app)
        return GridItem(
            "app:$pkg", TileKind.App, label, type, "", color, TileArt.App(pkg), emptyList(),
            Selected.Group(label, type, emptyList(), color), default = false, open = { Dock.open(ctx, pkg) }, pkg = pkg,
        )
    }

    /** A widget placed on the grid (GridWidgets.kt); gone when its kind isn't available (signed out). */
    private fun widget(id: String): GridItem? {
        val w = Widgets.byId(id)?.takeIf { it.place == io.github.zahakj.tandem.data.WidgetPlace.Grid } ?: return null
        val kind = Widgets.kind(w)?.takeIf { it.available() } ?: return null
        val name = kind.label(w)
        return GridItem(
            GridWidgets.key(id), TileKind.Widget, name, Tx.s(R.string.grid_type_widget), GridWidgets.span(GridWidgets.key(id)).label, kind.accent,
            TileArt.Symbol(Glyph.Layers, kind.accent), emptyList(), Selected.Group(name, Tx.s(R.string.grid_type_widget), emptyList(), kind.accent),
            default = false, open = {}, blurb = kind.blurb, widgetId = id,
        )
    }

    private fun game(g: Game, key: String, type: String): GridItem {
        val color = SystemColors.of(g.platform.id)
        return GridItem(
            key, if (key == "now") TileKind.Now else TileKind.Game, g.title, type, g.platform.name, color, TileArt.GameBox(g), listOf(g),
            Selected.GameItem(g), default = false, open = { NewWrap.press(ctx, g) }, game = g,
        )
    }

    private fun folder(f: io.github.zahakj.tandem.data.HomeFolder): GridItem {
        if (f.smart) return SmartFolders.tile(f)
        // A system arranged like a folder wears the system's own look (in the panel's header).
        f.system?.let { s ->
            systems[s]?.let { (lib, games) ->
                val t = system(lib, games)
                return GridItem(
                    "folder:${f.id}", TileKind.Folder, t.title, Tx.s(R.string.grid_type_system), t.detail, t.color, t.art, games, t.selected, default = false,
                    open = { SystemFolders.open(s) }, folderId = f.id, platformId = s, blurb = t.blurb, hidden = t.hidden,
                )
            }
        }
        val color = folderColor(f.color)
        val inside = f.items.mapNotNull { item(it) }
        val games = inside.flatMap { it.games }.distinct()
        // The icon pack's smart-folder art (Apps, Emulators...), else Tandem's drawn folder with a live mosaic of
        // what's inside (up to twelve things, four at a time).
        val names = FolderArtNames.of(f)
        val art = IconPacks.folderIcon(names)?.let { TileArt.Picture(it) }
            ?: TileArt.Folder(color, Glyph.Folder, inside.mapNotNull { t -> if (isSmart(t)) t.art else t.art.bare.takeIf { it !is TileArt.Folder } }.take(12), f.name.trim().take(1).uppercase().ifEmpty { null })
        return GridItem(
            "folder:${f.id}", TileKind.Folder, f.name, Tx.s(R.string.grid_type_folder), Tx.p(R.plurals.grid_items, inside.size), color,
            art, games,
            Selected.Group(f.name, Tx.p(R.plurals.grid_items, inside.size), games, color), default = false,
            open = { FocusMemory.forget(IconGrid.folderRoute(f.id)); IconGrid.openFolder = f.id }, folderId = f.id,
            // A present is not named: it counts among the rest.
            blurb = if (inside.isEmpty()) Tx.s(R.string.grid_folder_empty_blurb) else inside.filterNot { t -> t.game?.let(NewWrap::has) == true }.take(3).let { some ->
                if (some.isEmpty()) "" else Tx.names(some.map { it.title }) + if (inside.size > some.size) "…" else ""
            },
            packNames = names, hidden = f.hidden,
        )
    }

    /**
     * The tiles on the home grid now, in the default order (their slots are in IconGridStore). Folders hold
     * shortcuts, so a tile in a folder can be here too; a folder inside another folder isn't.
     */
    fun present(): List<String> {
        val c = IconGridStore.config
        val hidden = c.hidden.toHashSet()
        val nested = c.folders.flatMapTo(HashSet()) { f -> f.items.filter { it.startsWith("folder:") && it != "folder:${f.id}" } }
        val present = LinkedHashSet<String>()
        for (k in defaults) if (k !in hidden) present += k
        for (k in c.added) if (item(k) != null) present += k
        // A system arranged like a folder opens from the system's own tile.
        for (f in c.folders) if (f.system == null && Privacy.canShowHomeFolder(f) && "folder:${f.id}" !in nested) present += "folder:${f.id}"
        return present.toList()
    }

    /** The home grid's tiles, in the user's order (their slots without the gaps): their arrangement first, anything new after it. */
    fun arranged(): List<String> {
        val c = IconGridStore.config
        val present = present()
        val here = present.toHashSet()
        return io.github.zahakj.tandem.data.GridSlots.shown(slots(here), c.lanes, c.lanes, present).filter { it in here }
    }

    /**
     * Things that can be added to a grid that already shows [here] (the home grid's tiles, or a folder's): systems
     * and collections, built-in apps, single genres. Folders hold shortcuts, so being in some folder doesn't count.
     */
    fun addable(here: Set<String>): List<String> {
        val out = ArrayList<String>()
        for (k in defaults) if (k !in here) out += k
        if ("continue" in collections && "col:continue" !in here) out += "col:continue"
        for (id in collections.keys) if (isStatusCollection(id) && "col:$id" !in here) out += "col:$id"
        if ("allapps" !in here) out += "allapps"
        for (a in BuiltInApps.all) if (a.key !in here && a.key !in defaults) out += a.key
        for (g in genres.keys) { val k = "genre:$g"; if (k !in here) out += k }
        return out
    }

    /** What sorting a folder needs to know about [key] (FolderSort). */
    fun sortFacts(key: String): io.github.zahakj.tandem.data.FolderSort.Facts? {
        val it = item(key) ?: return null
        return io.github.zahakj.tandem.data.FolderSort.Facts(
            it.title,
            lastPlayed = it.games.maxOfOrNull { g -> g.meta.lastPlayed } ?: 0L,
            played = it.games.sumOf { g -> g.meta.playSeconds },
            added = it.games.maxOfOrNull { g -> g.meta.firstSeen } ?: 0L,
            system = it.game?.platform?.name ?: it.platformId?.let { id -> systems[id]?.first?.platform?.name }.orEmpty(),
            folder = it.kind == TileKind.Folder,
        )
    }
}

@Composable
internal fun rememberCatalog(libs: List<PlatformLibrary>): GridCatalog {
    val ctx = LocalContext.current
    val hidden = Privacy.view
    val config = IconGridStore.config
    val pack = IconPacks.version
    val running = nowPlaying()?.game?.key
    // Apps installed or removed (package broadcasts), not every return to Tandem: a new catalog rebuilds every tile.
    val packages = io.github.zahakj.tandem.Emulators.changes
    // Renamed or re-iconed apps (AppPrefs) show at once.
    val apps = io.github.zahakj.tandem.data.AppPrefs.data
    // Widgets placed on the grid come and go with the widget list.
    val widgets = io.github.zahakj.tandem.data.WidgetStore.config.widgets
    // The tiles' words (types, counts, blurbs) are made with the catalog: a new language makes a new one.
    val lang = io.github.zahakj.tandem.Lang.revision.intValue
    // Where Tandem's own apps stand (the bar, the dock, here).
    val own = OwnApps.state(ctx)
    val counts = GameCounts.mode
    val catalog = fromLibrary(libs, io.github.zahakj.tandem.data.OwnStore.data, hidden, config, pack, running, packages, apps, widgets, lang, own, counts, carry = { old, new -> new.after(old) }) {
        // A tile is made once, when it is asked for, and may name the games in it or show one: made again as presents come and go.
        NewWrap.wrapped
        GridCatalog(ctx, libs)
    }
    // And the one the other screen shows, which otherwise stays as it was when the highlight came to it.
    val waited = remember { arrayOf(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { NewWrap.waits }) }
    LaunchedEffect(catalog) {
        val now = NewWrap.waits
        if (waited[0] == now) return@LaunchedEffect
        waited[0] = now
        val on = IconGrid.spot?.takeIf { it.game == null && it.games.isNotEmpty() } ?: return@LaunchedEffect
        catalog.item(on.key)?.takeIf { it.selected == on.selected && !it.same(on) }?.let { IconGrid.spot = it }
    }
    return catalog
}

// --- Sizes ----------------------------------------------------------------------------------------------------

/** Where the highlighted icon's name tag starts below the icon (just over its outline), and how far it reaches. */
private val FocusLabelTop = 5.dp
val FocusLabelReach = 28.dp

private fun Dp.roundToPxIn(d: androidx.compose.ui.unit.Density): Int = with(d) { roundToPx() }

/** Room beyond the grid's own for a tile picked up: it rises, grows and tilts, and has a ring and a glow. */
private val LiftedRoom = 28.dp

/** Laid out this much taller, over what is above it, and [side] wider at both sides, with its place kept as it was. */
private fun Modifier.reachUp(room: Dp, side: Dp = 0.dp): Modifier = layout { m, c ->
    val r = room.roundToPx()
    val w = side.roundToPx()
    val p = m.measure(c.copy(maxWidth = c.maxWidth + w * 2, maxHeight = c.maxHeight + r))
    layout(p.width - w * 2, p.height - r) { p.place(-w, -r) }
}

/**
 * How far a grid that scrolls down reaches up while a tile is [held] in its first row, and until it is down again:
 * a list cuts what it draws at its own edge. Nothing once it is scrolled, where rows end under what is above.
 */
@Composable
private fun rememberLiftReach(state: LazyGridState, held: Boolean): Dp {
    val up = rememberInHand(held)
    val first by remember(state) { androidx.compose.runtime.derivedStateOf { !state.canScrollBackward } }
    return if (up && first) LiftedRoom else 0.dp
}

/** How far a tile lifted beside the screen's edge moves in, so that all of it, grown and tilted, stays on the screen. */
internal object LiftLean {
    /** The ring and its gap at their widest, and a little air. */
    private val Ring = 12.dp

    /** [inset]: the tile's distance from the edge at rest; [focusScale]: the theme's growth of a highlighted tile. */
    fun of(tile: Dp, inset: Dp, focusScale: Float): Dp =
        (tile * ((focusScale.coerceIn(1f, 1.12f) + 0.12f - 1f) / 2f + 0.025f) + Ring - inset).coerceAtLeast(0.dp)
}

/** [held], and for the moment a tile let go takes to come down. */
@Composable
private fun rememberInHand(held: Boolean): Boolean {
    var up by remember { mutableStateOf(false) }
    LaunchedEffect(held) { if (held) up = true else { kotlinx.coroutines.delay(500); up = false } }
    return held || up
}

/** Room above and below the grid while its icons are on their way from the old rows (GridGlide.kt): as much as a screen's. */
private val ZoomRoom = 400.dp

/** A single row's icons take this share of the height; the rest is the details above the row and the focus room. */
private const val SingleRowShare = 0.52f

/** Icon size, gap and how many fit, worked out from the space there is. */
class GridMetrics internal constructor(
    val tile: Dp, val gap: Dp, val rows: Int, val cols: Int, val label: Dp, val margin: Dp, val pad: Dp,
    /** The one-row view's plan (OneRow.kt): [tile] is then the chosen tile and [slot] what the grid gives each. */
    internal val row: RowPlan? = null,
) {
    /** What one tile takes on the grid, and the space between two. */
    val slot: Dp get() = row?.slot ?: tile
    val slotGap: Dp get() = row?.gap ?: gap
    val cell: Dp get() = tile + label
}

internal fun gridMetrics(w: Dp, h: Dp, mode: String, across: Int, gapShare: Float, labels: Boolean, focusLabels: Boolean = false, rows: Int = 0): GridMetrics {
    val margin = 30.dp
    val a = across.coerceIn(4, 10)
    val g = gapShare.coerceIn(0.08f, 0.6f)
    // Sideways scrolling shows a peek of the next column, so you can tell there's more.
    val peek = if (mode == "horizontal") 0.42f else 0f
    val units = a + (a - 1) * g + if (peek > 0f) g + peek else 0f
    var tile = (w - margin * 2) / units
    val label = if (labels) (tile.value * 0.2f).coerceIn(15f, 20f).dp else 0.dp
    // Room above and below the icons for a highlighted icon to grow and glow.
    // The highlighted icon's name tag hangs below it ([FocusLabelReach]), so the last row needs room for it too.
    val pad = (tile * g * 0.6f).coerceAtLeast(if (focusLabels) FocusLabelReach + 4.dp else FocusRoom)
    if (mode == "vertical") {
        return GridMetrics(tile, tile * g, Int.MAX_VALUE, a, label, margin, pad)
    }
    if (rows > 0) {
        // Fixed rows: the icons grow to fill the height, but never so big that fewer than about
        // three and a half fit across (the bottom screen is narrow).
        val r = rows.coerceIn(1, GridScale.MAX_ROWS)
        val basePad = if (focusLabels) FocusLabelReach + 4.dp else FocusRoom
        val lab = if (labels) 18.dp else 0.dp
        var t = (h - basePad * 2 - lab * r) / (r + g * (r - 1))
        val grown = t * g * 0.6f
        if (grown > basePad) t = (h - grown * 2 - lab * r) / (r + g * (r - 1))
        t = if (r == 1) {
            // One row, like the 3DS HOME menu zoomed all the way in: big icons, about three and a half across (two
            // and a half on the narrow bottom screen), leaving room above the row for the highlighted item's details.
            min(min(t, (h - basePad * 2) * SingleRowShare), (w - margin * 2) / (2.6f + 2.6f * g))
        } else {
            min(t, (w - margin * 2) / (3.4f + 3.4f * g))
        }.coerceAtLeast(24.dp)
        val gp = t * g
        val cols = floor(((w - margin * 2 + gp) / (t + gp)).toDouble()).toInt().coerceAtLeast(1)
        return GridMetrics(t, gp, r, cols, lab, margin, (t * g * 0.6f).coerceAtLeast(basePad))
    }
    // Never so big that not even one row fits.
    tile = min(tile, h - pad * 2 - label)
    val gap = tile * g
    val rows = floor(((h - pad * 2 + gap) / (tile + label + gap)).toDouble()).toInt().coerceAtLeast(1)
    return GridMetrics(tile, gap, rows, a, label, margin, pad)
}

/** The one-row view's sizes. A wide tile or widget is laid out at the chosen tile's scale, so its gap grows with it. */
private fun rowMetrics(w: Dp, h: Dp, r: io.github.zahakj.tandem.data.OneRow): GridMetrics {
    val p = RowPlan.of(w, h, r)
    val cols = ceil((w / (p.slot + p.gap)).toDouble()).toInt().coerceAtLeast(1)
    return GridMetrics(p.chosen, p.gap * (p.chosen / p.slot), 1, cols, 0.dp, 30.dp, p.pad, p)
}

// --- The home screen -------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IconGridHome(libs: List<PlatformLibrary>) {
    IconPacksDriver()
    androidx.compose.runtime.DisposableEffect(Unit) { IconGrid.composed++; onDispose { IconGrid.composed-- } }
    // Holding Y picks a tile up while the grid is on screen (gridCanGrab says when, press by press).
    remember { io.github.zahakj.tandem.GrabCharge.armed = ::gridCanGrab; io.github.zahakj.tandem.GrabCharge.menuFirst = ::menuOnPress }
    val ctx = LocalContext.current
    val look = Store.settings.look
    val route = Route.Home.key
    val catalog = rememberCatalog(libs)
    val moving = IconGrid.moving?.takeIf { it.folder == null }
    val present = rememberMade(catalog) { catalog.present() }
    val presentSet = remember(present) { present.toHashSet() }
    // The slots' keys (empty spots included) and the tiles', filled in below once the grid knows its rows; read by
    // the button handlers.
    val view = remember { arrayOf(emptyList<String>(), emptyList()) }
    // A running game gets the Resume page left of the grid (not a tile); recent games get the strip on top.
    val running = if (moving == null && look.nowPlaying) resumable() else null
    ResumeLanding(running)
    // The wide first card: the running games (the Resume page), then the last ones played (Continue card); L2 / R2
    // step through them on it.
    val deck = rememberContinueDeck(moving == null)
    val cardGame = deck.getOrNull(ContinueDeck.shown(deck.map { it.key }, HomeExtras.cardKey))
    val cardRunning = cardGame?.let { runningOf(it) }
    val recent = rememberRecentGames()
    val recentKeys = if (HomeExtras.recentShown && moving == null) recent.map { HomeExtras.recentKey(it) } else emptyList()

    // Package changes, not every return: each check asks the package manager about every pinned app.
    val packages = io.github.zahakj.tandem.Emulators.changes
    // In the edge at the top the dock, the tools and both corners are one (EdgeTop.kt); the foot has a line of hints.
    val strip = EdgeBar.top(look)
    val showDock = HomeStore.settings.showDock && !strip
    val dock = remember(HomeStore.settings.dock, packages, look.dockCount, showDock) {
        if (showDock) Dock.pinned(ctx).take(look.dockCount.coerceIn(1, 16)) else emptyList()
    }
    val dockKeys = if (showDock) listOf("app:*") + dock.map { "app:$it" } else emptyList()
    val resumeKeys = if (cardGame != null) listOf(HomeExtras.RESUME) else emptyList()

    // Y: the tile menu, or Add here on an empty spot (or close the running game on the Resume page); X there switches
    // games; L1 / R1 zoom; L2 the Recently played strip. Y while moving a tile carries it instead.
    InterceptButtons(true) { b ->
        // A grid folder open on top owns the buttons: what it lets through (Y on an empty spot) must not reach the
        // Resume page or a tile remembered behind it.
        val free = Nav.route == Route.Home && !Nav.overlayOpen && Layers.top == null && FolderPopup.route == null &&
            IconGrid.openFolder == null
        val at = FocusMemory.get(route)
        val mv = IconGrid.moving
        val onCard = cardGame != null && HomeExtras.cardFocused
        when {
            // Select while moving: the tile goes back and is marked, and several can be picked (GridSelect.kt).
            mv != null && mv.folder == null && !mv.carried -> {
                when (b) {
                    Button.Y -> carryMove()
                    // X (or Select): the tile goes back, marked, and more can be marked for a bulk action.
                    Button.X, Button.Select -> GridSelect.fromMove()
                    // L1 / R1: a screen along, or back.
                    Button.L1, Button.R1 -> moveTilePage(if (b == Button.R1) 1 else -1, IconGrid.screenLines)
                    else -> Unit
                }
                true
            }
            !free -> false
            // A tile carried, or tiles marked: search would open over a job half done, so its button waits.
            b == Button.Search && (mv != null || GridSelect.on(null)) -> true
            (b == Button.Select || b == Button.X) && GridSelect.on(null) -> {
                at?.takeIf { it in view[1] }?.let { GridSelect.toggle(null, it) }
                true
            }
            // The wide card (while it really has the highlight): Y closes the game it shows when that one is running
            // (twice), else its options; X switches between running games; L2 / R2 step through the card's games. R2
            // is the card's before the side panel's, which shares it; it can come as the Side panel command alone
            // (Page down rebound elsewhere), and is still R2 here while Side panel is on R2.
            onCard && (b == Button.Y || b == Button.Grab) -> {
                if (cardRunning != null) resumePageClose(ctx, cardRunning) else Nav.openMenu(cardGame!!)
                true
            }
            onCard && cardRunning != null && b == Button.X && RunningGames.list.size > 1 -> { Panels.openSwitcher(); true }
            onCard && deck.size > 1 && (b == Button.L2 || b == Button.R2 || b == Button.SidePanel && sidePanelOnR2()) -> {
                HomeExtras.stepCard(deck, if (b == Button.L2) -1 else 1)
                true
            }
            // Y held on a tile: it lifts off the grid and the D-pad moves it (A drops it, B puts it back).
            b == Button.Grab && Panels.focusedApp == null && mv == null && at != null && at in view[1] && grabbable(at) -> {
                pickUp(at, null, homeShown().slots)
                true
            }
            (b == Button.Y || b == Button.Grab) && Panels.focusedApp == null -> {
                val key = at?.takeIf { it in view[1] || isGapKey(it) && it in view[0] } ?: return@InterceptButtons false
                // Carrying a tile: only empty spots take it (A or Y there).
                if (mv == null || isGapKey(key)) IconGrid.openMenu(key, null)
                true
            }
            // The grid is laid out by hand, so it has no groups to page through: the shoulders zoom, one step a press,
            // and on step by step while held.
            b == Button.L1 || b == Button.R1 -> { IconGrid.zoomTap(if (b == Button.R1) 1 else -1); true }
            b == Button.L2 -> { HomeExtras.toggleRecent(); true }
            // The side panel (Pip, quick settings, notifications), as L2 brings the Recently played strip. On R2 by
            // default, where it shares the press with Page down (which has nothing to page here).
            (b == Button.R2 || b == Button.SidePanel) && Buttons.has(Command.SidePanel) -> { Panels.toggleSide(); true }
            else -> false
        }
    }
    // B while moving (or carrying a tile) puts the tile back; otherwise B on Home goes back to the first tile (never
    // leaves Tandem), past any empty spots.
    val anyMove = IconGrid.moving
    // A D-pad rest on a tile or folder fills its ring (GridDrop.DWELL_MS), then arms the folder. Idle while nothing is coming.
    LaunchedEffect(anyMove) {
        val mv = anyMove ?: return@LaunchedEffect
        while (IconGrid.moving === mv) {
            if (mv.dwellAct == null || mv.armed || mv.carried) { kotlinx.coroutines.delay(60); continue }
            androidx.compose.runtime.withFrameNanos { }
            mv.dwell = ((android.os.SystemClock.uptimeMillis() - mv.dwellSince).toFloat() / io.github.zahakj.tandem.data.GridDrop.DWELL_MS).coerceIn(0f, 1f)
            if (mv.dwell >= 1f) { mv.armed = true; Sounds.toggle(true); Feel.thump() }
        }
    }
    val homeSelect = IconGrid.selecting?.takeIf { it.folder == null }
    BackHandler(enabled = anyMove != null && (anyMove.folder == null || anyMove.carried)) { cancelMove() }
    // B always ends a move, whichever screen the grid is on: this one is added when the move starts, so it comes
    // before every handler registered earlier (with swapped screens one of those used to swallow B). A menu or the
    // keyboard over the grid keeps B for itself; with a folder open while carrying, B goes up a level there first.
    PriorityBack(
        anyMove != null && Nav.route == Route.Home && IconGrid.menu == null && TextEntry.request == null &&
            (IconGrid.openFolder == null || anyMove.folder != null && !anyMove.carried),
    ) { cancelMoveNow() }
    PriorityBack(
        homeSelect != null && anyMove == null && IconGrid.menu == null && IconGrid.openFolder == null && TextEntry.request == null,
    ) { GridSelect.clear() }
    // A move left alone for a minute goes back by itself, so it can never be stuck.
    LaunchedEffect(anyMove) {
        if (anyMove == null) return@LaunchedEffect
        while (IconGrid.moving === anyMove) {
            kotlinx.coroutines.delay(5_000)
            if (IconGrid.moving === anyMove && android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last > 60_000) {
                cancelMoveNow()
                Toasts.show(Tx.s(R.string.grid_move_cancelled))
            }
        }
    }
    // B while tiles are marked: the marks go (the tiles stay where they are).
    BackHandler(enabled = homeSelect != null && anyMove == null && Nav.route == Route.Home && !Nav.overlayOpen) { GridSelect.clear() }
    BackHandler(enabled = anyMove == null && homeSelect == null && Nav.route == Route.Home && !Nav.overlayOpen) {
        if (HomeExtras.recentOpen && FocusMemory.get(route)?.startsWith("recent:") == true) HomeExtras.toggleRecent()
        else view[1].firstOrNull()?.let {
            if (FocusMemory.get(route) == it) HomeBump.bump()
            FocusMemory.remember(route, it)
        }
        Nav.focusTick++
    }

    // On the bottom screen (screens swapped) the grid is like the 3DS bottom screen: fewer, bigger, touch-friendly
    // icons in fixed rows, and the highlighted item's name and details in a header above them.
    val slot = LocalScreenSlot.current
    val onBottom = slot == ScreenSlot.Bottom
    val px = LocalDensity.current.density
    val flow = SwapFx.flow(slot)
    // Touch drag and drop (GridDrag.kt): this box follows the finger over the grid and its folder popup.
    Box(Modifier.fillMaxSize().gridDragHost()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Beside that edge a wide single screen has the picture at its side instead of above.
            val beside = if (strip && BigPicture.on && !onBottom && look.gridHeroSplit > 0f && maxWidth > maxHeight * 1.5f) maxWidth * 0.44f else 0.dp
            val split = if (onBottom || look.gridHeroSplit <= 0f || beside > 0.dp) 0.dp else maxHeight * look.gridHeroSplit.coerceIn(0.15f, 0.55f)
            // One row its own way (OneRow.kt): it always glides, as a page of one row could not keep a tile in its place.
            val oneRow = oneRowOf(look)
            val mode = if (oneRow != null) "horizontal" else look.gridScroll
            val rows = if (onBottom) GridScale.below(look.gridRows, look.gridRowsBelow) else look.gridRows
            // One row of big icons: the highlighted item's details move into the room above the row (RowDetails), so the
            // bottom screen's header steps aside for them; the zoom hint keeps a strip where it stands.
            val single = rows == 1 && mode != "vertical"
            val zoomBelow = onBottom && !strip && HomeHints.zoomWithHome
            val headerH = if (!onBottom || strip) 0.dp else if (!single) BottomHeaderHeight else if (zoomBelow) ZoomStrip else 0.dp
            // Pip and the highlighted item's name get their own strip on top; the grid (and its focus room) starts below it.
            val captionH = if (strip) EdgeBar.StripDepth + 6.dp else if (onBottom) 0.dp else CaptionHeight
            // The strip's words take their ink from the wallpaper behind them; where neither ink reads, one soft
            // shade along the top edge, under everything here (StripInk).
            val inks = rememberStripInks()
            if (!onBottom && !strip) StripShade(inks, Modifier.align(Alignment.TopStart).fillMaxWidth().height(captionH * 2.5f))
            val dockH = if (strip) EdgeFootHeight else if (showDock) 74.dp else 44.dp
            // Shown always, the strip has its own room above the grid. Shown with L2 it slides over the top of the grid
            // instead, so opening it never changes the number of rows (which would move every tile to a new column).
            val stripAlways = ExtrasStore.settings.recentStrip == "always"
            val stripH = if (stripAlways && recent.isNotEmpty() && moving == null) 120.dp else 0.dp
            val areaH = maxHeight - split - dockH - stripH - headerH - captionH
            val focusLabels = false // the highlighted name now sits beside Pip, not under the tile
            // Remembered: a new GridMetrics object on every recomposition made the whole grid recompose on each move.
            val labels = Titles.under(TitleSpot.IconGridHome) && oneRow == null
            val m = remember(maxWidth - beside, areaH, mode, look.gridAcross, look.gridGap, labels, rows, oneRow) {
                if (oneRow != null) rowMetrics(maxWidth - beside, areaH, oneRow) else gridMetrics(maxWidth - beside, areaH, mode, look.gridAcross, look.gridGap, labels, focusLabels, rows)
            }
            // A page shows whole columns only, centred: the next page starts just off the screen, never peeking in.
            val pageSide = if (mode == "paged") ((maxWidth - beside - (m.tile * m.cols + m.gap * (m.cols - 1))) / 2).coerceAtLeast(m.margin) else m.margin
            // How far the scale goes here, with the header the bottom screen has over more than one row.
            val manyH = areaH + headerH - if (onBottom && !strip) BottomHeaderHeight else 0.dp
            val names = Titles.under(TitleSpot.IconGridHome)
            val most = remember(maxWidth, manyH, look.gridScroll, look.gridGap, names) {
                GridScale.mostRows(maxWidth, manyH, look.gridScroll, look.gridGap, names) to GridScale.mostColumns(maxWidth, manyH, look.gridGap, names)
            }
            // Room left above the (vertically centred) single row, for the details.
            val detailsH = if (single && oneRow == null && split == 0.dp) ((areaH - m.cell - m.pad * 2) / 2).coerceAtLeast(0.dp) else 0.dp
            SwapFx.tileCorner = with(LocalDensity.current) { (m.tile * look.gridRoundness.coerceIn(0f, 0.5f)).toPx() }
            val corner = m.tile * look.gridRoundness.coerceIn(0f, 0.5f)
            // The slots: a lane per row (sideways) or per column (up and down). Each tile sits in its saved slot, kept
            // through a change of rows when it still fits (GridSlots). While a tile moves, its live slots (read as a fresh
            // list, so everything below follows each step).
            val paged = mode == "paged"
            val vertical = mode == "vertical"
            val lanes = if (vertical) m.cols else m.rows.coerceAtLeast(1)
            val page = if (paged) m.cols else 0
            val config = IconGridStore.config
            // Widgets cover more than one cell: their sizes in slot terms (a moving widget may have a new size).
            val spans = config.spans
            val mvSpan = moving?.span
            val ext = remember(spans, presentSet, vertical, moving?.key, mvSpan) {
                val all = spans.filterKeys { it in presentSet }.let { if (moving != null && mvSpan != null) it + (moving.key to mvSpan) else it }
                all.mapValues { GridSlots.extent(it.value, vertical) }
            }
            val stored = rememberMade(catalog, present, lanes, ext, page) { GridSlots.shown(catalog.slots(presentSet), config.lanes, lanes, present, ext, page) }
            val slots = moving?.order?.toList() ?: stored
            // A free canvas past the last tile: two screens of empty columns (rows up and down), whole pages when paged.
            // Only what is placed is saved; the empty end is never kept.
            val screenLines = if (vertical) ((areaH - m.pad * 2 + m.gap) / (m.cell + m.gap)).toInt().coerceAtLeast(1) else m.cols
            val count = GridSlots.shownCount(slots, lanes, minEmpty = screenLines * 2, atLeast = if (vertical) 0 else m.cols, page = page, ext = ext)
            val owners = remember(slots, lanes, ext, page) { GridSlots.owners(slots, lanes, ext, page) }
            val cells = rememberSame(rememberMade(slots, count, catalog, presentSet) {
                List(count) { i -> slots.getOrNull(i)?.takeIf { it in presentSet }?.let { catalog.item(it) } }
            })
            // A cell another item covers (a widget's other cells) shows nothing and takes no focus.
            val keys = remember(cells, owners) {
                cells.mapIndexed { i, it -> it?.key ?: if (owners.getOrElse(i) { -1 }.let { o -> o >= 0 && o != i && cells.getOrNull(o) != null }) coveredKey(i) else gapKey(i) }
            }
            val focusKeys = remember(keys) { keys.filter { !isCoveredKey(it) } }
            val items = remember(cells) { cells.filterNotNull() }
            val gridKeys = remember(items) { items.map { it.key } }
            // A highlighted empty spot stays the one it is on the screen when the rows change, not the one with its number.
            val spot = remember { arrayOfNulls<Pair<String, Int>>(1) }
            val laneCount = remember { intArrayOf(lanes) }
            if (laneCount[0] != lanes) {
                val old = view[0]
                val i = FocusMemory.get(route)?.takeIf(::isGapKey)?.let(old::indexOf) ?: -1
                spot[0] = if (i < 0) null else GridScale.spotAfter(i, laneCount[0], lanes, old, keys)?.let { n -> keys[n] to i }
                spot[0]?.let { FocusMemory.remember(route, it.first) }
                laneCount[0] = lanes
            }
            view[0] = keys
            view[1] = gridKeys
            val shownNow = remember(slots, presentSet, lanes, ext, page) { GridShown(GridSlots.trim(slots), presentSet, lanes, ext, page) }
            IconGrid.home = shownNow
            // The tile menu is composed in the app root (IconGridMenuHost), above the blurred screen.
            val tileSet = remember(gridKeys) { gridKeys.toHashSet() }
            val areaW = maxWidth - beside
            HomeSays {
                if (oneRow != null) IconGrid.rowRoom = areaW to areaH
                IconGrid.wide = maxWidth > maxHeight * 1.5f
                IconGrid.onBottom = onBottom; IconGrid.tileDp = m.slot; IconGrid.gapDp = m.slotGap
                if (mode != "vertical") GridScale.shown = m.rows
                GridScale.most = most.first; GridScale.mostAcross = most.second
                IconGrid.screenLines = screenLines
                IconGrid.home = shownNow; IconGrid.menuData = catalog to gridKeys; IconGrid.homeTiles = tileSet
            }
            // "Pocket" has the game played last in its wide tile: changed while the game is still in front.
            LaunchedEffect(catalog) { Pocket.played() }
            // Another way to scroll is another grid: the tile that had the highlight goes, and gets it back in the new one.
            val way = remember { arrayOf(look.gridScroll) }
            val turned = remember(look.gridScroll) { (way[0] != look.gridScroll).also { way[0] = look.gridScroll } }
            // Off the screen (another layout put on, whether this one is let go or kept ready) it promises nothing.
            val slotAsleep = LocalSlotAsleep.current
            val gone = remember { booleanArrayOf(false) }
            androidx.compose.runtime.DisposableEffect(Unit) { gone[0] = false; onDispose { gone[0] = true } }
            val here = remember(slotAsleep) { { !gone[0] && !slotAsleep() } }
            if (turned) remember(look.gridScroll) { FocusMemory.get(route)?.let { FocusMemory.promise(route, it, goes = true, here = here) } }
            LaunchedEffect(look.gridScroll) { if (turned) Nav.focusTick++ }
            val target = rememberFocusTarget(route, recentKeys + resumeKeys + focusKeys + dockKeys)
            // The highlight handed to another one, maybe pages away: nothing on the way there takes it.
            remember(target) { target?.let { FocusMemory.promise(route, it, here = here) } }
            // Make it yours on Icon names: the highlight goes to the first tile for as long, since a card of another
            // kind has no name to show, and back where it was after.
            val named = Studio.namesHeld
            val wasOn = remember { arrayOfNulls<String>(1) }
            LaunchedEffect(named) {
                val first = focusKeys.firstOrNull()
                if (named && first != null && FocusMemory.get(route) !in focusKeys) {
                    wasOn[0] = FocusMemory.get(route) ?: ""
                    FocusMemory.remember(route, first); Nav.focusTick++
                } else if (!named && wasOn[0] != null) {
                    wasOn[0]?.takeIf { it.isNotEmpty() }?.let { FocusMemory.remember(route, it) }
                    wasOn[0] = null; Nav.focusTick++
                }
            }
            // Each widget's size on screen, by key, for drawing it.
            val widgetSpans = remember(spans, mvSpan, moving?.key) { if (moving != null && mvSpan != null) spans + (moving.key to mvSpan) else spans }
            val stripOver = !stripAlways && recentKeys.isNotEmpty()
            // While the strip is over the grid, the grid fades back (it isn't covered by a dark band).
            val gridAlpha by animateFloatAsState(if (stripOver) 0.35f else 1f, Motion.soft(), label = "grid-dim")
            // Moving down from the strip into the grid (or to the dock) puts the strip away again.
            val closeStrip: () -> Unit = { if (stripOver) HomeExtras.recentOpen = false }
            // Under the edge, up to the screen's own.
            if (strip && (split > 0.dp || beside > 0.dp)) GridHeroBanner(items, cardGame, if (beside > 0.dp) Modifier.fillMaxHeight().width(beside * 1.12f) else Modifier.fillMaxWidth().height(captionH + split), edge = true, beside = beside > 0.dp)
            Column(Modifier.fillMaxSize().padding(start = beside)) {
                if (captionH > 0.dp) Spacer(Modifier.height(captionH))
                if (headerH > 0.dp) Spacer(Modifier.height(headerH))
                if (strip) Spacer(Modifier.height(split)) else if (split > 0.dp) GridHeroBanner(items, cardGame, Modifier.fillMaxWidth().height(split))
                if (stripAlways) RecentStrip(route, target, if (moving == null) recent else emptyList())
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    Box(Modifier.fillMaxSize().padding(bottom = dockH).zoomNudge(IconGrid.openFolder == null && FolderPopup.route == null).graphicsLayer { alpha = gridAlpha * (if (GridDrag.drag != null) 0.9f else 1f) }, contentAlignment = if (oneRow != null) Alignment.TopCenter else Alignment.Center) {
                        if (items.isEmpty() && cardGame == null) {
                            EmptyGrid(libs.isNotEmpty())
                        } else {
                            val card: (@Composable (Modifier) -> Unit)? = cardGame?.let { g -> { mod -> ResumePage(g, cardRunning, deck, route, target, mod) } }
                            DimmedInDock(oneRow != null, Modifier.rowGlides(oneRow, m.row)) {
                                TileGrid(
                                    cells, keys, owners, widgetSpans, route, target, m, corner, mode, look.gridScroll, labels, moving, card, pageSide,
                                    onFocus = { item -> closeStrip(); Panels.focusedApp = null; Selection.follow(later = true, pass = item::passing) { IconGrid.spot = item; Selection.current = item.selected } },
                                    onResumeFocus = closeStrip, spot = spot[0],
                                )
                            }
                        }
                        if (oneRow != null && items.isNotEmpty()) m.row?.let { p -> OneRowDetails(
                            items, cardGame, oneRow, p, Modifier.swapArrive(slot, 160f, 0f, flow * 20f * px),
                        ) }
                        if (detailsH > 28.dp && items.isNotEmpty()) RowDetails(
                            items, cardGame, onBottom,
                            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(detailsH).swapArrive(slot, 160f, 0f, -flow * 20f * px),
                        )
                    }
                    if (!stripAlways) RecentStrip(route, target, if (moving == null) recent else emptyList(), overlay = true, modifier = Modifier.align(Alignment.TopCenter))
                }
            }
            // Over the grid's own place, so that it comes and goes with one row while the icons are on their way.
            if (onBottom && !strip) {
                val header by animateFloatAsState(if (!single) 1f else 0f, Motion.fade(if (!single) 200 else 120), label = "grid-header")
                var zoomW by remember { mutableStateOf(0.dp) }
                if (header > 0f) BottomGridHeader(Modifier.fillMaxWidth().padding(end = if (zoomBelow) zoomW + 12.dp else 0.dp).height(BottomHeaderHeight).graphicsLayer { alpha = header }.swapArrive(slot, 180f, 0f, -flow * 24f * px))
                // The caption strip's zoom hint, at the end of the header here; up into the strip as one row takes the header away.
                if (zoomBelow) Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 18.dp).onSizeChanged { zoomW = (it.width / px).dp }
                        .graphicsLayer { translationY = ((BottomHeaderHeight / 2 - 2.dp).toPx() - size.height / 2) * header }.swapArrive(slot, 180f, 0f, -flow * 24f * px).yieldsToToast(),
                ) { ZoomHint(null, Modifier, words = look.hintStyle == "words") }
            }
            // In the edge, the ground under the dock and both corner hints is one piece (EdgeBar.kt); they stand on it as they are.
            // Without a dock the corners still have it.
            val footEdge = !strip && EdgeBar.dock(look) && (showDock || gridCorners())
            val foot = remember { EdgeBar.Now() }
            // A folder open over the grid ends short of the screen's foot: nothing of this looks out from under it.
            val under = Modifier.underFolder()
            if (footEdge) EdgeGround(foot, true, Modifier.align(Alignment.BottomCenter).then(under).swapArrive(slot, 300f, 0f, 64f * px, damping = 0.9f))
            if (showDock) PillDock(dock, target, maxWidth >= FootRoom, Modifier.align(Alignment.BottomCenter).padding(bottom = if (footEdge) 3.dp else 10.dp).then(under).swapArrive(slot, 300f, 0f, 64f * px, 0.92f, 200f, damping = 0.7f).onPlaced { SwapFx.dock = it }.onFocusChanged { if (it.hasFocus) closeStrip() }, foot.takeIf { footEdge })
            if (strip) {
                val away = openOver() || WidgetUi.menuFor != null || moving != null || GridSelect.on(null) || LayoutSwitch.open
                EdgeTop(if (HomeStore.settings.showDock) remember(HomeStore.settings.dock, packages, look.dockCount) { Dock.pinned(ctx).take(look.dockCount.coerceIn(1, 16)) } else emptyList(), away, Modifier.align(Alignment.TopCenter).swapArrive(slot, 220f, 0f, -flow * 16f * px))
                // The bar has the top: what a message says stands on the foot's line, in place of the hints.
                val note = ToastPlace.rememberSpot().also { it.foot = true }
                EdgeFoot(away, !onBottom && ScreenRoles.alone, Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(start = beside).height(EdgeFootHeight).onGloballyPositioned { note.header = it.boundsInRoot(); note.name = note.header.deflate(20f * px) }.yieldsToToast(ToastPlace.now === note).swapArrive(slot, 340f, 0f, 20f * px))
            } else GridCornerHints(maxWidth >= FootRoom, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (footEdge) EdgeBar.RestDepth else dockH).then(under).swapArrive(slot, 340f, 0f, 20f * px), foot.takeIf { footEdge })
            // The icon grid has no top bar: the system bar (SystemBar.kt) sits centred in its caption strip instead,
            // the name before it ending short of it.
            val barW = if (strip) 0.dp else headerSystemBarWidth()
            val sideW = if (barW > 0.dp) (maxWidth - barW) / 2 else 0.dp
            var endW by remember { mutableStateOf(150.dp) }
            // Room for a line of words up to the bar (or the readouts).
            val note = if (!onBottom && !strip && moving == null && (if (barW > 0.dp) sideW else maxWidth - endW) > NoteRoom) ToastPlace.rememberSpot() else null
            note?.style = inks.style(MaterialTheme.typography.titleMedium.forNames(), atEnd = false).copy(color = inks.start)
            // As the name and the readouts beside it: gone while something is open over the grid, whose edge would cut it.
            val barAlpha by animateFloatAsState(if (openOver()) 0f else 1f, Motion.timed(90, easing = Motion.Prompt), label = "grid-bar")
            val topEdge = !onBottom && barW > 0.dp && EdgeBar.tools(look)
            if (topEdge) {
                val top = remember { EdgeBar.Now() }
                // Gone into the rail with its icons while something is open over the grid or an icon is moved.
                val comes by animateFloatAsState(if (openOver() || moving != null || LayoutSwitch.open) 0f else 1f, Motion.move(), label = "grid-edge")
                androidx.compose.runtime.SideEffect { top.tray = (barW + EdgeBar.TopPad * 2).value * px }
                EdgeGround(top, false, Modifier.align(Alignment.TopCenter).swapArrive(slot, 220f, 0f, -flow * 16f * px)) { comes }
            }
            if (!onBottom && !strip) GridLogo(
                inks,
                // Trying layouts the name gives way to the try-on pill, which sits in this strip.
                moving == null && !single && !LayoutSwitch.open,
                if (moving == null && !LayoutSwitch.open) barName()?.let { it to barCrumb().orEmpty() } else null,
                Modifier.align(Alignment.TopStart).fillMaxWidth().height(captionH).padding(start = 12.dp, end = if (barW > 0.dp) sideW + barW + (if (topEdge) EdgeBar.TopClear else 16.dp) else endW + 30.dp).swapArrive(slot, 220f, 0f, -flow * 16f * px)
                    .then(if (note != null) Modifier.onGloballyPositioned { note.name = it.boundsInRoot(); note.header = note.name }.yieldsToToast(ToastPlace.now === note) else Modifier),
            )
            if (!onBottom && !strip && moving == null) Box(Modifier.align(Alignment.TopCenter).height(captionH).swapArrive(slot, 220f, 0f, -flow * 16f * px), contentAlignment = Alignment.Center) {
                // The strip is hardly taller than an icon, and its top is the screen's.
                androidx.compose.runtime.CompositionLocalProvider(LocalBarPlace provides BarPlace(if (topEdge) Palette.Text else inks.start, 1.1f)) { HeaderSystemBar(Modifier.graphicsLayer { alpha = barAlpha }) }
            }
            // Where the other layouts show their groups, the grid says what its shoulders do: zoom.
            // The battery and the clock are the last thing in the strip, as at the end of the top bar.
            if (!onBottom && !strip) GridEnd(
                inks, maxWidth >= FootRoom,
                Modifier.align(Alignment.TopEnd).height(captionH).padding(end = 18.dp).widthIn(max = if (barW > 0.dp) sideW - (if (topEdge) EdgeBar.TopClear + 18.dp else 28.dp) else maxWidth / 2)
                    .onSizeChanged { endW = (it.width / px).dp }.swapArrive(slot, 220f, 0f, -flow * 16f * px).yieldsToToast(note == null || ToastPlace.now !== note),
            )
            // In the caption strip (its name is hidden while moving), or over the bottom screen's header.
            val hint = IconGrid.moving?.takeIf { it.folder == null || it.carried }
            if (hint != null) MoveHint(hint.carried, GridWidgets.idOf(hint.key) != null || (hint.folder == null && io.github.zahakj.tandem.data.GridSizes.sizable(hint.key) && (hint.span ?: GridWidgets.span(hint.key)) != io.github.zahakj.tandem.data.GridSpan.ONE), Modifier.align(Alignment.TopCenter).padding(top = if (onBottom) 10.dp else 1.dp))
            else SelectPill(null, Modifier.align(Alignment.TopCenter).padding(top = if (onBottom) 10.dp else 1.dp))
        }

        HomeFolderPanel(catalog)
        AddToHomePanel(catalog, presentSet)
        GamePickPanel()
        // The tile being dragged, over everything here (the folder popup too).
        DragGhost()
    }
}

/**
 * Pip in the corner with the highlighted item's name beside it: Tandem's logo on the icon grid. The name lives here,
 * in one fixed spot that cross-fades as you move, instead of on a tag under the tile where it crowded the grid.
 * [bar]: the highlighted system bar button's name, alone and with its line, which take the same spot, as beside the other layouts' Pip.
 */
@Composable
private fun GridLogo(inks: StripInks, nameAllowed: Boolean, bar: Pair<String, String>?, modifier: Modifier) {
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val showName = io.github.zahakj.tandem.data.ExtrasStore.settings.focusLabels // titles-ok: the name beside Pip, not under a tile
    val passing = io.github.zahakj.tandem.Selection.passing
    val name = bar?.second ?: passing?.title ?: when (val s = io.github.zahakj.tandem.Selection.current) {
        is io.github.zahakj.tandem.Selected.GameItem -> NewWrap.name(s.game)
        is io.github.zahakj.tandem.Selected.System -> s.library.platform.name
        is io.github.zahakj.tandem.Selected.Group -> s.title
        else -> ""
    }
    // Pip and the name step aside whenever anything opens over the grid (a folder, a menu, a panel, search), so
    // neither peeks out above a popup's edge; the name also while a tile is being moved (the move hints use the strip).
    val popup = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || IconGrid.menu != null ||
        IconGrid.openFolder != null || IconGrid.adding || FolderPopup.route != null || StartMenu.open
    val covered = popup || (bar == null && !nameAllowed) || IconGrid.selecting != null
    val logoAlpha by animateFloatAsState(if (popup) 0f else 1f, Motion.timed(90, easing = Motion.Prompt), label = "grid-logo-alpha")
    val nameAlpha by animateFloatAsState(if (covered) 0f else 1f, Motion.timed(90, easing = Motion.Prompt), label = "grid-name-alpha")
    // Covered, it keeps what it said: a folder's first game isn't written over the folder's name on the way in, and the
    // name needn't change on the way out. Changed before it is all there again, it is simply the new one.
    val said = remember { arrayOf(name to (bar?.first ?: name)) }
    if (!covered) said[0] = name to (bar?.first ?: name)
    Row(modifier.graphicsLayer { alpha = logoAlpha }, verticalAlignment = Alignment.CenterVertically) {
        Pip(30.dp, mood = if (hour in 0..5) 2 else 0)
        if (showName || bar != null) {
            // In the ink that reads on the wallpaper behind it (StripInk).
            val words: @Composable (Pair<String, String>) -> Unit = { (n, short) ->
                val text: @Composable (String) -> Unit = {
                    OneLine(it, inks.style(MaterialTheme.typography.titleMedium.forNames(), atEnd = false), Modifier.padding(start = 10.dp), inks.start)
                }
                // A bar button's line goes before a word of it would be cut.
                if (n != short) FirstThatFits(Modifier, { text(n) }, { text(short) }) else if (n.isNotEmpty()) text(n)
            }
            // While the held D-pad runs past, the name is simply there with the highlight: without any transition, as one
            // that is over at once still draws the old name under the new for a frame, every name along the way.
            if (passing != null && !covered) Box(Modifier.weight(1f).graphicsLayer { alpha = nameAlpha }, contentAlignment = Alignment.CenterStart) { words(said[0]) }
            else AnimatedContent(
                said[0], Modifier.weight(1f).graphicsLayer { alpha = nameAlpha },
                // No size change of its own: growing out of no name at all, it cut the new one at both ends.
                // One after the other: both there at once is two names printed over each other.
                // Nor any change at all while the held D-pad runs past, or as a popup hands the highlight back: the name
                // is there with the highlight.
                transitionSpec = { if (io.github.zahakj.tandem.Selection.passing != null || Layers.handedBack || androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { nameAlpha } < 1f) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None using null else (fadeIn(Motion.timed(150, delayMillis = 70)) + slideInVertically(Motion.timed(150, delayMillis = 70)) { it / 3 }) togetherWith fadeOut(Motion.timed(70)) using null },
                contentAlignment = Alignment.CenterStart,
                label = "grid-name",
            ) { words(it) }
        }
    }
}

/** The line over the grid on the bottom screen: what is highlighted. */
private val BottomHeaderHeight = 86.dp

/** What the zoom hint takes at the top of the bottom screen where one row of icons has no header. */
private val ZoomStrip = 44.dp

/** The least room for a message in place of the highlighted item's name. */
private val NoteRoom = 230.dp

/** A folder, a panel of tiles or the Start panel or anything as large as the screen is open over the icon grid. */
private fun openOver() = IconGrid.openFolder != null || IconGrid.adding || FolderPopup.route != null || StartMenu.open || Sheet.open > 0

/** The strip above the icon grid for Pip and the highlighted item's name. */
private val CaptionHeight = 36.dp

/**
 * The caption strip's end: the zoom hint, then the battery and the clock. Where there isn't room for all of it the
 * readouts stay whole: the hint goes from its word to its picture, then altogether.
 */
@Composable
private fun GridEnd(inks: StripInks, foot: Boolean, modifier: Modifier) {
    // Away with Pip while something is open over the grid, and for the hints that take the strip while moving things.
    val covered = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || IconGrid.menu != null ||
        IconGrid.openFolder != null || IconGrid.adding || FolderPopup.route != null || StartMenu.open ||
        IconGrid.moving != null || IconGrid.selecting != null || LayoutSwitch.open
    val alpha by animateFloatAsState(if (covered) 0f else 0.85f, Motion.timed(90, easing = Motion.Prompt), label = "grid-status")
    val words = Store.settings.look.hintStyle == "words"
    val hints = if (!HomeHints.zoomWithHome || foot && rowHintsAtFoot()) emptyList() else buildList<@Composable () -> Unit> {
        if (words) add { ZoomHint(inks, Modifier, words = true) }
        add { ZoomHint(inks, Modifier, words = false) }
    }
    val nothing: @Composable () -> Unit = {}
    val choices = hints + nothing
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (hints.isNotEmpty()) {
            FirstThatFits(Modifier.weight(1f, fill = false), *choices.toTypedArray())
            if (statusWanted()) Spacer(Modifier.width(12.dp))
        }
        BarMusicSign(Modifier.graphicsLayer { this.alpha = (alpha / 0.85f).coerceIn(0f, 1f) }, 28.dp, live = !covered)
        // In the strip's ink, whole: a chosen ink is not thinned.
        StatusThatFits(
            Modifier.studioAnchor("topbar").graphicsLayer { this.alpha = if (inks.now.end == null) alpha else (alpha / 0.85f).coerceIn(0f, 1f) },
            shadow = inks.style(androidx.compose.ui.text.TextStyle.Default, atEnd = true).shadow, ink = inks.end,
        )
    }
}

/** L1 and R1 around "Zoom", quiet in the caption strip; away while anything is open over the grid. No [inks]: on a ground of its own, as X and Y beside the dock. */
@Composable
private fun ZoomHint(inks: StripInks?, modifier: Modifier, words: Boolean) {
    val covered = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || IconGrid.menu != null || IconGrid.openFolder != null ||
        IconGrid.adding || FolderPopup.route != null || StartMenu.open || IconGrid.moving != null || IconGrid.selecting != null ||
        LayoutSwitch.open
    val alpha by animateFloatAsState(if (covered) 0f else 0.85f, Motion.timed(90, easing = Motion.Prompt), label = "grid-zoom-hint")
    // As the readouts beside it: over a wallpaper, in the ink chosen for it, whole.
    val seen = { if (inks != null && inks.now.end == null) alpha else (alpha / 0.85f).coerceIn(0f, 1f) }
    val ground = if (inks == null) Modifier.clip(BarShape).background(Palette.Card.copy(alpha = 0.7f)).padding(horizontal = 7.dp, vertical = 6.dp) else Modifier
    val ink = inks?.end ?: Palette.Text
    // A magnifier between L1 and R1 (Button hints: icons), or the word.
    if (!words) return Box(modifier.graphicsLayer { this.alpha = seen() }.then(ground)) { ZoomGlyphHint(tappable = !covered, color = ink) }
    Row(modifier.graphicsLayer { this.alpha = seen() }.then(ground), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ButtonHint("L1", "", Palette.Lavender, tappable = !covered)
        Text(Tx.s(R.string.screens_switch_zoom), style = MaterialTheme.typography.labelLarge.let { inks?.style(it, atEnd = true) ?: it }, color = ink, maxLines = 1)
        ButtonHint("R1", "", Palette.Lavender, tappable = !covered)
    }
}

/**
 * The grid of icons, scrolling sideways, by page, or up and down; the Resume page leads it while a game runs. [cells]
 * are its slots (null: an empty spot), [keys] their keys.
 */
@Composable
private fun TileGrid(
    cells: List<GridItem?>, keys: List<String>, owners: IntArray, spans: Map<String, io.github.zahakj.tandem.data.GridSpan>,
    route: String, target: String?, m: GridMetrics, corner: Dp, mode: String, scroll: String, labels: Boolean,
    moving: MovingTile?, card: (@Composable (Modifier) -> Unit)?, pageSide: Dp, onFocus: (GridItem) -> Unit, onResumeFocus: () -> Unit = {},
    /** An empty spot highlighted as the rows changed: its key now, and the slot it had. */
    spot: Pair<String, Int>? = null,
) {
    val state = rememberRouteGridState("home:icons:$scroll")
    val vertical = mode == "vertical"
    val paged = mode == "paged"
    // Lazy indices of tiles are shifted by one while the Resume page sits first.
    val off = if (card != null) 1 else 0
    val targetIndex = keys.indexOf(target)
    val movingIndex = moving?.takeIf { !it.carried }?.let { mv -> keys.indexOf(mv.key) } ?: -1
    val keep = when {
        movingIndex >= 0 -> movingIndex + off
        target == HomeExtras.RESUME && card != null -> 0
        targetIndex >= 0 -> targetIndex + off
        else -> -1
    }
    // Pages keep themselves in view (below): a scroll from here would leave the grid between two pages.
    KeepScrollOnReorder(state, keys, off)
    // Where the highlight is, or is headed (SlotFocus.want): the pages, the z order and the scrolling follow it.
    val nav = remember { SlotFocus().also { it.want = targetIndex } }
    val lanes = if (vertical) m.cols else m.rows.coerceAtLeast(1)
    val cellH = if (labels) m.cell else m.tile
    val labelRoom = if (labels) m.label else 0.dp
    // A widget taller than the grid (two rows high with one row of icons) is drawn as tall as the grid, at the size
    // that fits, instead of running past the row and being cut.
    fun fitSpan(span: io.github.zahakj.tandem.data.GridSpan) =
        if (vertical) span.copy(w = span.w.coerceAtMost(lanes)) else span.copy(h = span.h.coerceAtMost(lanes))
    val density = LocalDensity.current
    val reach = rememberLiftReach(state, held = vertical && movingIndex >= 0)
    val wide = remember(spans, vertical, lanes) { spans.mapValues { fitSpan(it.value) } }
    val laid = remember(keys, m, vertical, paged, pageSide, wide, off, density, reach) {
        with(density) {
            ZoomSpec(
                keys, lanes, vertical, m.slot.toPx(), (if (vertical) m.gap else m.slotGap).roundToPx(), m.gap.roundToPx(),
                (if (vertical) cellH else m.slot).roundToPx(), (if (vertical) m.pad + reach else m.row?.lead ?: if (paged) pageSide else m.margin).roundToPx(),
                page = if (paged) m.cols else 0, room = (m.margin + m.tile * 0.25f).toPx(), row = m.row != null, off = off, spans = wide,
            )
        }
    }
    // The highlighted tile may have another slot now, though it never lost the highlight.
    val rows = remember { intArrayOf(lanes) }
    if (rows[0] != lanes) {
        rows[0] = lanes
        if (targetIndex >= 0) nav.want = targetIndex
        // An empty spot goes by its number, and that is another one now: the focus moves on to it (FollowSlots).
        if (spot != null && spot.first == target && spot.first != gapKey(spot.second)) nav.pending = spot.first
    }
    val glide = remember { RowGlide() }
    val zoom = rememberTileZoom(state, laid, targetIndex, { nav.want }, spot, main = true, aside = glide::asideNow)
    // One row its own way: the same tiles, each drawn by its distance from the highlight (OneRow.kt). One size while a
    // tile is moved or dragged: places are then as the grid has them.
    val rowShape = rememberRowForm(m)
    fun longOf(i: Int): Int = keys.getOrNull(i)?.let { wide[it] }?.let { if (vertical) it.h else it.w } ?: 1
    fun wideOf(i: Int): Int = keys.getOrNull(i)?.let { spans[it] }?.w ?: 1
    glide.width = ::wideOf
    val dragged by remember { androidx.compose.runtime.derivedStateOf { GridDrag.drag != null } }
    RowDriver(glide, rowShape, flat = moving?.carried == false || dragged, keys) { i -> wideOf(i).toFloat() }
    if (rowShape != null) KeepRow(
        state, nav, glide,
        // Where the highlight really is: the D-pad moves it without this being composed again.
        { keys.indexOf(FocusMemory.get(route)).let { i -> if (i >= 0) i + off else if (FocusMemory.get(route) == HomeExtras.RESUME && off == 1) 0 else keep } },
        off, keys, held = movingIndex >= 0 || dragged,
    )
    KeepTileInView(state, if (paged || rowShape != null && movingIndex < 0) -1 else keep, vertical, follow = movingIndex >= 0, clear = if (vertical) m.pad + LiftedRoom else 0.dp,
        long = longOf(keep - off))
    // One ring for the whole grid that travels from tile to tile (TravelRing.kt); not while a tile is being moved.
    val travel = rememberTravelRing(moving == null)
    // While the rows change the ring stays round its tile, which is on its way from its old place and size.
    glide.box = { glide.ring(state, off)?.let { r ->
        val by = if (!zoom.gliding) null else FocusMemory.get(route)?.let(zoom::shift)
        if (by == null) r else {
            val s = zoom.scale
            val at = r.center + by
            androidx.compose.ui.geometry.Rect(at.x - r.width * s / 2f, at.y - r.height * s / 2f, at.x + r.width * s / 2f, at.y + r.height * s / 2f)
        }
    } }
    travel?.rail = glide.box.takeIf { rowShape != null }
    travel?.along = { if (zoom.gliding) zoom.scale }
    IconGrid.row = glide.takeIf { rowShape != null }
    val ringGap = with(LocalDensity.current) { 3.5.dp.toPx() }
    // Every tile's picture is decoded ahead into the image memory cache, at the size tiles draw it, nearest the
    // highlighted tile first. Columns scrolling in then show their art in their first frame (a memory hit draws at
    // once, with no crossfade) instead of popping in one by one.
    val preCtx = LocalContext.current
    val prePx = tilePx(m.tile)
    // Not while a zoom has the icons on their way: all of them asked for at once cost it a frame in the middle.
    LaunchedEffect(cells, prePx) {
        zoom.atRest()
        val loader = coil.Coil.imageLoader(preCtx)
        val from = targetIndex.coerceAtLeast(0)
        val files = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            cells.indices.sortedBy { kotlin.math.abs(it - from) }.asSequence()
                .mapNotNull { (cells[it]?.art?.bare as? TileArt.Picture)?.file }.distinct().take(240).toList()
        }
        for (some in files.chunked(8)) {
            some.forEach { f -> loader.enqueue(sizedRequest(preCtx, f, prePx)) }
            kotlinx.coroutines.delay(GridFollow.FRAME_NANOS / 1_000_000)
        }
    }
    WarmCovers(cells, nav, lanes, m.tile, zoom)
    // Big consoles' wide art and logos too (GridBigTiles.kt), so they never pop in.
    LaunchedEffect(cells, spans, prePx) {
        zoom.atRest()
        val big = cells.filterNotNull().filter { it.kind != TileKind.Widget && spans[it.key] != null }
        if (big.isNotEmpty()) BigArt.warm(preCtx, big, spans, prePx)
    }
    // Pages, like the 3DS HOME menu: when focus crosses to the next page, the whole strip slides one page along
    // (one emphasized 220 ms tween, a plain scroll: every tile stays drawn, nothing fades). The distance is worked out
    // from tiles that are laid out now, instead of animateScrollToItem towards a tile that isn't laid out yet (which
    // estimates the way and can jump there).
    if (paged) {
        val perPage = (m.rows * m.cols).coerceAtLeast(1)
        // The highlight handed to a tile that may be on another page (a widget just added, a tile put back): its page
        // turns up first, or it is never laid out and can't take the focus. The other grids bring it in (KeepTileInView).
        LaunchedEffect(Nav.focusTick, target, targetIndex) {
            if (nav.pending != null) return@LaunchedEffect // the D-pad is on its way to one
            if (targetIndex >= 0) nav.want = targetIndex else if (target == HomeExtras.RESUME && card != null) nav.want = SlotFocus.CARD
        }
        val at = if (movingIndex >= 0) movingIndex else nav.want
        val page = when {
            at >= 0 -> at / perPage
            at == -2 -> -1
            else -> 0
        }
        val opened = remember { booleanArrayOf(true) }
        LaunchedEffect(page, perPage, off, Nav.focusTick) {
            snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > 0 }
            // The first time (opening Home) it lands at once; afterwards it slides.
            val instant = opened[0] || Motion.style == AnimationStyle.Off
            opened[0] = false
            runCatching {
                if (page < 0) { if (instant) state.scrollToItem(0) else state.animateScrollToItem(0) }
                else state.slideToColumn(page * m.cols, off, m.rows, instant)
            }
        }
    }
    // Arriving with a swap (SwapFx.kt): each tile flies in from a scattered place against the flow and settles on a
    // spring, staggered by its distance from the highlighted tile. Worked out here once; the layer only reads a clock.
    val slot = LocalScreenSlot.current
    val flow = SwapFx.flow(slot)
    val px = LocalDensity.current.density
    val fi = targetIndex.coerceAtLeast(0)
    fun cell(i: Int): Pair<Int, Int> = if (vertical) (i % m.cols) to (i / m.cols) else (i / m.rows.coerceAtLeast(1)) to (i % m.rows.coerceAtLeast(1))
    val (fc, fr) = cell(fi)
    // Widgets whose first cell is composed now. When it scrolls out at the start edge while the widget's second
    // column (or row) still shows, that cell draws the widget instead (GridWidgetStandIn), so it never half vanishes.
    val anchorsOn = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    // Zooming, the icons take their new size a few a frame (TileTurns.kt). Names keep their own size, so with them all change at once.
    val turns = rememberTileTurns<GridMetrics>()
    // Whether what is here is drawn at its size (SizeWatch.kt).
    val watch = remember { SizeWatch.Grid() }
    androidx.compose.runtime.SideEffect {
        watch.zoom = zoom; watch.row = glide; watch.form = rowShape; watch.keys = keys; watch.lanes = lanes; watch.mode = mode; watch.slot = slot
    }
    remember(watch, state) { watch.scrolling = { state.isScrollInProgress } }
    SizeWatch.Follow(watch)
    // The items beside the highlighted one make room for it (GiveWay.kt); in the one-row view the row does that itself.
    val givePx = with(density) { minOf(GiveWay.MOST.dp, m.gap * GiveWay.OF_GAP).toPx() }
    val giveSide = if (LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -givePx else givePx
    fun slotNow(key: String, was: Int): Int = if (keys.getOrNull(was) == key) was else keys.indexOf(key)
    fun boxNow(i: Int): CellBox = cell(i).let { (c, r) -> (keys.getOrNull(i)?.let(wide::get) ?: io.github.zahakj.tandem.data.GridSpan.ONE).let { CellBox(c, r, it.w, it.h) } }
    val giving = travel?.give?.takeIf { rowShape == null }
    val tileContent: @Composable (Int, GridItem?) -> Unit = { i, item ->
        val (c, r) = cell(i)
        val dc = (c - fc).toFloat()
        val dr = (r - fr).toFloat()
        val dist = kotlin.math.hypot(dc, dr)
        val reach = (24f + 10f * minOf(dist, 5f)) * px
        val arrive = if (dist < 0.01f) {
            Modifier.swapArrive(slot, 20f, 0f, -flow * 34f * px, 0.62f, 120f)
        } else {
            Modifier.swapArrive(slot, 50f + minOf(dist, 7f) * 32f, dc / dist * reach, dr / dist * reach - flow * 84f * px, 0.72f, 150f)
        }
        val key = keys[i]
        val aside: (() -> Offset)? = giving?.let { g -> { g.at(key, boxNow(i), ::slotNow, ::boxNow).let { Offset(it.x * giveSide, it.y * givePx) } } }
        if (item == null && isCoveredKey(key)) {
            // Under a widget: room only, unless the widget's first cell has scrolled away (see anchorsOn).
            val o = owners.getOrElse(i) { -1 }
            val anchor = cells.getOrNull(o)?.takeIf { (it.kind == TileKind.Widget || spans[it.key] != null) && i == o + lanes }
            val w = anchor?.widgetId?.let { Widgets.byId(it) }
            if (anchor != null && w == null && anchor.kind != TileKind.Widget && anchorsOn[anchor.key] != true) {
                // A big console (GridSizes) whose first cell scrolled away: its second column draws it.
                GridBigStandIn(
                    anchor, fitSpan(spans[anchor.key] ?: io.github.zahakj.tandem.data.GridSpan.ONE), m.tile, cellH, m.gap, labelRoom, corner,
                    dx = if (vertical) 0.dp else m.tile + m.gap, dy = if (vertical) cellH + m.gap else 0.dp,
                )
            } else if (anchor != null && w != null && anchorsOn[anchor.key] != true) {
                val span = spans[anchor.key] ?: io.github.zahakj.tandem.data.GridSpan.ONE
                GridWidgetStandIn(
                    w, fitSpan(span), m.tile, cellH, m.gap, labelRoom,
                    dx = if (vertical) 0.dp else m.tile + m.gap, dy = if (vertical) cellH + m.gap else 0.dp,
                )
            } else CoveredSlot(m.tile, cellH)
        } else if (item == null) {
            // An empty spot: A opens Add here (with Paste while a tile is carried).
            val dropHere by remember(key) { androidx.compose.runtime.derivedStateOf { GridDrag.hover(null, key) > 0 } }
            EmptySlot(
                m.tile, corner, labelRoom,
                arrive.onTheWay(zoom, glide, key, aside).takesFocus(route, key, key == target),
                onFocus = { onFocus(EmptySpotItem) },
                onClick = { IconGrid.openMenu(key, null) },
                hovered = dropHere,
                here = zoom.gliding && key == target,
                left = zoom.gliding && spot != null && key != target && key == gapKey(spot.second),
            )
        } else if (item.kind == TileKind.Widget) {
            val w = item.widgetId?.let { Widgets.byId(it) }
            androidx.compose.runtime.DisposableEffect(item.key) {
                anchorsOn[item.key] = true
                onDispose { anchorsOn.remove(item.key) }
            }
            val span = spans[item.key] ?: io.github.zahakj.tandem.data.GridSpan.ONE
            val lifted by remember(item.key) { androidx.compose.runtime.derivedStateOf { GridDrag.lifted(item.key) } }
            val seen = remember(item.key, w?.type) { SizeWatch.Seen(item.key, SizeWatch.WIDGET + w?.type).apply { grid = watch } }
            remember(seen, span) { seen.span = span }
            if (w != null) GridWidgetCell(
                w, fitSpan(span), m.tile, cellH, m.gap, labelRoom,
                arrive.onTheWay(zoom, glide, key, aside).swapTile(item.key).studioAnchor("widgets").takesFocus(route, item.key, item.key == target),
                moving = moving?.key == item.key,
                onFocus = { onFocus(item) },
                // Held and moved by touch, it is dragged whole (it keeps its own taps and long press).
                drag = Modifier.gridTouch(item.key, null, item, span, watchOnly = true).graphicsLayer { alpha = if (lifted) 0.28f else 1f }
                    .holdToLift { if (IconGrid.moving == null && !GridSelect.on(null)) holdLift(item.key, null, homeShown().slots) },
                seen = seen,
            ) else CoveredSlot(m.tile, cellH)
        } else {
            // Only the tiles whose mark changes recompose.
            val marked by remember(item.key) { androidx.compose.runtime.derivedStateOf { GridSelect.marked(null, item.key) } }
            // A console made bigger (GridSizes): drawn over the cells it covers, kept track of like a widget's first cell.
            val tileSpan = spans[item.key]?.let(::fitSpan) ?: io.github.zahakj.tandem.data.GridSpan.ONE
            if (tileSpan != io.github.zahakj.tandem.data.GridSpan.ONE) androidx.compose.runtime.DisposableEffect(item.key) {
                anchorsOn[item.key] = true
                onDispose { anchorsOn.remove(item.key) }
            }
            val plain = tileSpan == io.github.zahakj.tandem.data.GridSpan.ONE && !labels && moving == null && rowShape == null
            // One place for both ways of drawing it, so that a tile keeps its state (and its focus) from one to the other.
            val here = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { nav.want }
            val sized = turns.turnOf(m, zoom.gliding && plain, first = item.key == target || i == here, far = i - here) { zoom.shows(key) }
            // The D-pad moved to it before it was made: it takes the highlight now.
            if (plain) LaunchedEffect(sized == null) { if (sized != null && nav.pending == item.key) runCatching { nav.requester(item.key).requestFocus() } }
            val seen = remember(item.key) { SizeWatch.Seen(item.key, "tile").apply { grid = watch } }
            remember(seen, tileSpan) { seen.span = tileSpan }
            // One not made yet is room and nothing else: there is no state of its own to keep, and no focus for it to take.
            if (sized == null) Spacer(Modifier.size(m.tile))
            else Box(arrive.onTheWay(zoom, glide, key, aside).swapTile(item.key).takesFocus(route, item.key, item.key == target).let { if (plain) it.asWide(sized.tile, m.tile) else it }) { IconTile(
                item, sized.tile, if (plain) cornerAt(sized.tile, m.tile, corner) else corner, TitleSpot.IconGridHome,
                moving = moving?.key == item.key,
                marked = marked,
                onFocus = { onFocus(item) },
                onClick = {
                    when {
                        GridSelect.on(null) -> GridSelect.toggle(null, item.key)
                        canOpen(item) -> { IconGrid.openedFrom = item.key; item.open() }
                    }
                },
                onLongClick = { if (GridSelect.on(null)) GridSelect.toggle(null, item.key) else if (IconGrid.moving == null) holdLift(item.key, null, homeShown().slots) },
                dragGrid = "".takeIf { item.kind != TileKind.Now },
                travel = travel,
                named = labels,
                span = tileSpan, cellH = if (plain) sized.tile else cellH, gap = sized.gap, labelRoom = labelRoom, seen = seen,
            ) }
        }
    }
    // A cell a wide item covers goes along with it.
    fun ownerOf(i: Int): String = owners.getOrElse(i) { -1 }.takeIf { it >= 0 && cells.getOrNull(it) != null }?.let { keys[it] } ?: keys[i]
    // A tile's own layer in the one-row view: its item's first cell and width, for a wide one's other cells too.
    fun rowSlotOf(i: Int): Modifier {
        val s = rowShape ?: return Modifier
        val o = owners.getOrElse(i) { -1 }.takeIf { it >= 0 && cells.getOrNull(it) != null } ?: i
        return Modifier.rowSlot(glide, s, i, o, wideOf(o))
    }
    // This grid takes drops (GridDrag.kt): the finger is mapped to its slots through the lazy grid's layout.
    val zone = rememberDropZone(null, state)
    androidx.compose.runtime.SideEffect {
        zone.off = off
        zone.vertical = vertical
        zone.lanes = lanes
        zone.keys = keys
        zone.owners = owners
        zone.tilePx = with(density) { m.slot.toPx() }
        zone.gapPx = with(density) { m.slotGap.toPx() }
        zone.turnPage = if (!paged) null else { dir ->
            val perPage = (m.rows * m.cols).coerceAtLeast(1)
            val pageNow = nav.want.coerceAtLeast(0) / perPage
            val last = (keys.size - 1).coerceAtLeast(0) / perPage
            nav.want = ((pageNow + dir).coerceIn(0, last)) * perPage
        }
    }
    val dropArea = Modifier.onGloballyPositioned { zone.coords = it }
    // Rows and columns hold under a fast or held D-pad: focus moves slot by slot (SlotFocus).
    val moveKeys = Modifier.onPreviewKeyEvent { e -> LiftRelease.take(e) || moving != null && handleMoveKey(e, lanes, vertical, if (paged) m.cols else 0) || slotKey(e, nav, route, keys, owners, lanes, vertical, state::places) }
    // The Resume page going (its game closed): it fades where it stood and the tiles glide over, instead of jumping.
    val cardGone = remember { intArrayOf(0, 0) }
    if (card == null && cardGone[0] == 1) cardGone[1]++
    cardGone[0] = off
    val place = reorderPlacement(keys, cardGone[1], still = zoom.gliding)
    // A row put in its place at once (KeepRow) starts the grid's animator over: its icons are there, not fading in.
    val tileIn: androidx.compose.animation.core.FiniteAnimationSpec<Float>? = if (rowShape != null) null else androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)
    val cardItem: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.() -> Modifier = {
        Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = Motion.fade(240))
    }
    // The grid scrolls after the highlight itself (FollowSlots), never by focus: pages slide (above), the rest glides.
    val scrolling: @Composable (@Composable () -> Unit) -> Unit = { content -> NoAutoScrolling(content) }
    val widgetsAt = off + cells.size
    FollowSlots(
        state, nav, vertical, lanes, first = off, slots = cells.size, pad = m.margin + m.tile * 0.25f, follow = !paged && movingIndex < 0, row = glide.takeIf { rowShape != null },
        still = { !zoom.gliding }, long = ::longOf,
    ) { want ->
        when {
            want >= 0 -> want + off
            want == SlotFocus.CARD && off == 1 -> 0
            want == SlotFocus.WIDGETS -> widgetsAt
            else -> -1
        }
    }
    val resumeFocus = Modifier.onFocusChanged { if (it.isFocused) { nav.left(SlotFocus.CARD); onResumeFocus() } }
    // The soft edges the tiles end at (pages need none: nothing sits at an edge between slides), and the ring over them with the tiles.
    val fade = if (paged) null else rememberEdgeFade(state, horizontal = !vertical)
    val edges = remember(fade, density, vertical, reach) {
        val up = with(density) { if (vertical) reach.toPx() else 0f }
        // While they change size without a soft edge, tiles glide on past it (zoomRoom); a soft edge cuts them there.
        fun past(px: Int) = if (fade != null && (fade.start() > 0.001f || fade.end() > 0.001f)) 0f else px.toFloat()
        RingEdges(!vertical, with(density) { (fade?.length ?: 0.dp).toPx() }, { fade?.start?.invoke() ?: 0f }, { fade?.end?.invoke() ?: 0f }, { up + past(zoom.over.first) }, { past(zoom.over.second) })
    }
    // The travelling ring, over the tiles and the same size as their grid; it waits while a swap flies them in.
    val ringLayer: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
        if (travel != null) Spacer(
            Modifier.matchParentSize().travelOverlay(travel, ringGap, edges) {
                SwapFx.clock(slot).floatValue < SwapFx.IDLE / 2f
            },
        )
    }
    scrolling {
        if (vertical) Box(Modifier.fillMaxSize()) {
            val (overStart, overEnd) = zoom.over
            LazyVerticalGrid(
                GridCells.Fixed(m.cols),
                Modifier.reachUp(reach).fillMaxSize().then(moveKeys).then(dropArea).then(if (fade == null) Modifier else Modifier.fadingEdges(fade)).zoomRoom(zoom, overStart to overEnd, androidx.compose.foundation.gestures.Orientation.Vertical),
                state = state,
                contentPadding = with(density) { PaddingValues(start = m.margin, end = m.margin, top = m.pad + reach + overStart.toDp(), bottom = m.pad + 8.dp + overEnd.toDp()) },
                horizontalArrangement = Arrangement.spacedBy(m.gap),
                verticalArrangement = Arrangement.spacedBy(m.gap),
            ) {
                if (card != null) item(HomeExtras.RESUME, span = { GridItemSpan(maxLineSpan) }) {
                    card(cardItem().fillMaxWidth().height(m.tile * 1.9f).then(zoom.glidesCard()).then(resumeFocus))
                }
                itemsIndexed(cells, key = { i, _ -> keys[i] }, contentType = { i, it -> cellType(keys[i], it) }) { i, item ->
                    // Only the tiles gaining or losing focus recompose for their z order, not every visible tile.
                    val front by remember(i) { androidx.compose.runtime.derivedStateOf { i == nav.want } }
                    val land = rememberLanding(keys[i])
                    // Built anew where it was drawn at another size than it has (SizeWatch.kt).
                    androidx.compose.runtime.key(SizeWatch.turn(keys[i])) { Box((if (isGapKey(keys[i])) Modifier else if (zoom.gliding) Modifier else Modifier.animateItem(fadeInSpec = if (zoom.landing) null else tileIn, placementSpec = if (land != null) null else place).landed(land)).then(zoom.glides(keys[i], ownerOf(i))).zIndex(if (front || land != null || keys[i] == moving?.key) 1f else 0f).slotFocus(nav, keys[i], i), contentAlignment = Alignment.Center) { tileContent(i, item) } }
                }
                if (Widgets.homeVisible()) item("widgets", span = { GridItemSpan(maxLineSpan) }) {
                    // Its own row scrolls by focus as before; the grid glides to it (FollowSlots).
                    Box(Modifier.onFocusChanged { if (it.hasFocus) nav.left(SlotFocus.WIDGETS) }) { PaddedScrolling { HomeWidgetsRow(inset = 0.dp) } }
                }
            }
            ringLayer()
        } else {
            val height = m.cell * m.rows + m.gap * (m.rows - 1) + m.pad * 2
            // Paged: room after the last tiles for the rest of the last page, so every page (the last too) can sit
            // in exactly the same place.
            val perPage = (m.rows * m.cols).coerceAtLeast(1)
            val usedCols = ceil(cells.size / m.rows.coerceAtLeast(1).toFloat()).toInt()
            val pageCols = ceil(cells.size / perPage.toFloat()).toInt().coerceAtLeast(1) * m.cols
            val endPad = m.row?.tail ?: if (paged) pageSide + (m.tile + m.gap) * (pageCols - usedCols).coerceAtLeast(0) else m.margin + m.tile * 0.6f
            // The same while the rows change: the icons come from places above and below the new ones.
            val room = if (zoom.gliding) ZoomRoom else LiftedRoom
            val (overStart, overEnd) = zoom.over
            glide.over = overStart + overEnd
            Box(Modifier.fillMaxWidth().padding(top = m.row?.top ?: 0.dp).height(height).then(dropArea)) {
                LazyHorizontalGrid(
                    GridCells.Fixed(m.rows),
                    // Taller than its place, evenly: a tile picked up rises, grows and tilts, and its glow would end in a
                    // straight line at the edge of a list no taller than its rows.
                    Modifier.fillMaxWidth().wrapContentHeight(unbounded = true).height(height + room * 2)
                        .then(moveKeys).then(if (fade == null) Modifier else Modifier.fadingEdges(fade)).zoomRoom(zoom, overStart to overEnd, androidx.compose.foundation.gestures.Orientation.Horizontal),
                    state = state,
                    contentPadding = with(density) { PaddingValues(start = (m.row?.lead ?: if (paged) pageSide else m.margin) + overStart.toDp(), end = endPad + overEnd.toDp(), top = m.pad + room, bottom = m.pad + room) },
                    horizontalArrangement = Arrangement.spacedBy(m.slotGap),
                    verticalArrangement = Arrangement.spacedBy(m.gap),
                ) {
                    if (card != null) item(HomeExtras.RESUME, span = { GridItemSpan(maxLineSpan) }) {
                        val wide = (m.tile + m.gap) * minOf(4, m.cols - 1).coerceAtLeast(2) - m.gap
                        if (rowShape != null) {
                            // As tall as the row lets it, and no wider than reads as one of its tiles.
                            val cardW = m.slot * 2.2f
                            Box(cardItem().rowCard(glide, rowShape, with(density) { cardW.roundToPx() }), contentAlignment = Alignment.Center) {
                                card(Modifier.fillMaxWidth().height(m.tile).then(zoom.glidesCard()).then(resumeFocus))
                            }
                        } else card(cardItem().width(wide).fillMaxHeight().then(zoom.glidesCard()).then(resumeFocus))
                    }
                    itemsIndexed(cells, key = { i, _ -> keys[i] }, contentType = { i, it -> cellType(keys[i], it) }) { i, item ->
                        // Only the tiles gaining or losing focus recompose for their z order, not every visible tile.
                        val front by remember(i) { androidx.compose.runtime.derivedStateOf { i == nav.want } }
                        val land = rememberLanding(keys[i])
                        // Built anew where it was drawn at another size than it has (SizeWatch.kt).
                        androidx.compose.runtime.key(SizeWatch.turn(keys[i])) { Box((if (isGapKey(keys[i])) Modifier else if (zoom.gliding) Modifier else Modifier.animateItem(fadeInSpec = if (zoom.landing) null else tileIn, placementSpec = if (land != null) null else place).landed(land)).then(zoom.glides(keys[i], ownerOf(i))).zIndex(if (front || land != null || keys[i] == moving?.key) 1f else 0f).slotFocus(nav, keys[i], i).then(rowSlotOf(i)), contentAlignment = Alignment.Center) { tileContent(i, item) } }
                    }
                }
                ringLayer()
            }
            if (paged) {
                val perPage = m.rows * m.cols
                val pages = ceil(cells.size / perPage.toFloat()).toInt()
                if (pages > 1) PageDots(pages, (nav.want.coerceAtLeast(0)) / perPage)
            }
        }
    }
}

/**
 * Tiles glide into a new slot on a spring (moving one or many, a widget making room, Tidy up, a sort, Undo),
 * following the animation style, but only through [reorderPlacement]. Empty spots never do: one the grid brings in at
 * its end (Down past the last row) was placed after the last tile first and glided over to its column, so the
 * highlight slid sideways.
 */
private fun tilePlacement(): androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset> = when (Motion.style) {
    AnimationStyle.Off -> androidx.compose.animation.core.snap()
    AnimationStyle.Minimal -> tween(160)
    else -> androidx.compose.animation.core.spring(0.8f, androidx.compose.animation.core.Spring.StiffnessMediumLow, androidx.compose.ui.unit.IntOffset(1, 1))
}

/**
 * [tilePlacement] for a moment after the tiles' order changes ([order]), and no glide the rest of the time, nor for a
 * change that comes while the zoom has them all on their way ([still]). Scrolling a new line in, the grid can lay a tile out beside its slot for a frame before it lands; with
 * the glide always on, that tile slid sideways into its column (Down past the bottom of a folder).
 */
@Composable
private fun reorderPlacement(vararg order: Any?, still: Boolean = false): androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>? {
    val gliding = remember(*order) { mutableStateOf(!still) }
    LaunchedEffect(gliding) { kotlinx.coroutines.delay(800); gliding.value = false }
    return if (gliding.value) tilePlacement() else null
}

/**
 * Scrolls a sideways grid so tile column [col] starts the viewport: at once ([instant]) or in one emphasized slide.
 * Worked out from a tile that is laid out now (columns are all the same width), so it never jumps.
 */
private suspend fun LazyGridState.slideToColumn(col: Int, off: Int, rows: Int, instant: Boolean) {
    val info = layoutInfo
    val ref = info.visibleItemsInfo.firstOrNull { it.index >= off }
    if (ref == null) { scrollToItem(col * rows.coerceAtLeast(1) + off); return }
    val stride = ref.size.width + info.mainAxisItemSpacing
    val refCol = (ref.index - off) / rows.coerceAtLeast(1)
    val delta = (ref.offset.x + (col - refCol) * stride).toFloat()
    if (kotlin.math.abs(delta) < 1f) return
    if (instant) scrollBy(delta)
    else animateScrollBy(delta, tween(Motion.screenMs.coerceAtLeast(1), easing = Motion.EmphasizedDecelerate))
}

/** Keeps the target tile on screen when the grid opens or focus is handed back (sideways grids check x, not y). */
@Composable
private fun KeepTileInView(state: LazyGridState, index: Int, vertical: Boolean, follow: Boolean = false, lanes: Int = 0, clear: Dp = 0.dp, long: Int = 1) {
    val roomPx = with(LocalDensity.current) { KeepRoom.toPx() }
    // Room a tile in hand needs before the edge the rows end at, past which its rise and ring would be cut.
    val clearPx = with(LocalDensity.current) { (if (follow) clear else 0.dp).toPx() }
    val latest by androidx.compose.runtime.rememberUpdatedState(index)
    // A widget or a big tile lies over the cells after its own: all of it is brought in, not its first cell.
    val cells by androidx.compose.runtime.rememberUpdatedState(long)
    val opening = remember(state) { booleanArrayOf(true) }
    // Only when the grid opens, when focus is handed back (focusTick) or while a tile is being moved ([follow]).
    // Not on every D-pad move: the focused tile is already being scrolled into view smoothly by focus itself, and
    // jumping here as well snapped the whole grid by several columns at once (the "blink" when scrolling sideways).
    LaunchedEffect(state, Nav.focusTick, if (follow) index else Unit) {
        val index = latest
        if (index < 0) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > index }
        val info = state.layoutInfo
        val it = info.visibleItemsInfo.firstOrNull { v -> v.index == index }
        val start = if (it == null) 0 else if (vertical) it.offset.y else it.offset.x
        val size = (if (it == null) 0 else if (vertical) it.size.height else it.size.width).let { one -> if (one == 0) 0 else one + (cells - 1) * (one + info.mainAxisItemSpacing) }
        // It may open on a screen of another size (the screens swapped): at its start if the tile is in view there too.
        val lead = if (!opening[0] || it == null) null else info.visibleItemsInfo.firstOrNull { v -> v.index == 0 }?.let { v ->
            GridFollow.toStart((if (vertical) v.offset.y else v.offset.x).toFloat(), start.toFloat(), size.toFloat(), info.viewportEndOffset.toFloat(), roomPx)
        }
        opening[0] = false
        runCatching {
            when {
                lead != null -> state.scrollBy(lead)
                // Off screen, in a grid of even lines ([lanes]): scroll by whole lines from a tile that is laid out, as
                // the D-pad would. A jump (scrollToItem) made the grid place the tiles it brings in after the last one
                // it had and glide them over, so the empty spot below the last row slid in sideways.
                it == null && lanes > 0 && info.visibleItemsInfo.isNotEmpty() -> {
                    val ref = info.visibleItemsInfo.first()
                    val refStart = if (vertical) ref.offset.y else ref.offset.x
                    val refSize = if (vertical) ref.size.height else ref.size.width
                    val at = refStart + (index / lanes - ref.index / lanes) * (refSize + info.mainAxisItemSpacing)
                    if (at < info.viewportStartOffset) state.scrollBy(at - info.viewportStartOffset - maxOf(roomPx, clearPx))
                    else state.scrollBy((at + refSize - info.viewportEndOffset + roomPx).toFloat())
                }
                // Off screen: bring it in, clear of the faded edge.
                it == null -> { state.scrollToItem(index); if (index > 0) state.scrollBy(-roomPx) }
                // Partly hidden: move just enough to show it whole, not a page.
                start < info.viewportStartOffset + clearPx -> state.scrollBy(start - info.viewportStartOffset - maxOf(roomPx, clearPx))
                // One longer than the grid starts where the grid does.
                start + size > info.viewportEndOffset -> state.scrollBy(minOf(start + size - info.viewportEndOffset + roomPx, (start - info.viewportStartOffset).toFloat()))
            }
        }
    }
}

/** Lazy content types: tiles, empty spots, cells under a widget and widgets compose differently. */
private fun cellType(key: String, item: GridItem?): Int = when {
    item == null && isCoveredKey(key) -> 2
    item == null -> 1
    item.kind == TileKind.Widget -> 3
    else -> 0
}

/** So many pages have a dot each; with more, one line says where you are. */
internal const val PAGE_DOTS = 12
private val PageLine = 138.dp

/** The lit part of the line for [pages] pages: where it starts and how long it is, in parts of the line. */
internal fun pageLit(pages: Int, current: Int): Pair<Float, Float> {
    val long = (1f / pages.coerceAtLeast(1)).coerceAtLeast(0.1f)
    return (1f - long) * current.coerceIn(0, (pages - 1).coerceAtLeast(0)) / (pages - 1).coerceAtLeast(1) to long
}

/** Which page it is, under the grid: dots, or past [PAGE_DOTS] pages a slim line with the part you are at lit. */
@Composable
internal fun PageDots(pages: Int, current: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        if (pages > PAGE_DOTS) {
            val (from, long) = pageLit(pages, current)
            val at by androidx.compose.animation.core.animateFloatAsState(from, tween(Motion.screenMs.coerceAtLeast(1), easing = Motion.EmphasizedDecelerate), label = "page-line")
            val rtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val rest = Palette.Muted.copy(alpha = 0.5f)
            val lit = Palette.Text
            Spacer(Modifier.padding(bottom = 3.dp).size(PageLine, 6.dp).drawBehind {
                val round = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                drawRoundRect(rest, cornerRadius = round)
                val x = if (rtl) 1f - at - long else at
                drawRoundRect(lit, androidx.compose.ui.geometry.Offset(x * size.width, 0f), androidx.compose.ui.geometry.Size(long * size.width, size.height), round)
            })
        } else Row(Modifier.padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in 0 until pages) {
                val on = p == current
                Box(Modifier.size(if (on) 8.dp else 6.dp).clip(CircleShape).background(if (on) Palette.Text else Palette.Muted.copy(alpha = 0.5f)))
            }
        }
    }
}

/** The highlighted tile's art above the grid, when the hero split is on. */
@Composable
private fun GridHeroBanner(items: List<GridItem>, card: Game?, modifier: Modifier, edge: Boolean = false, beside: Boolean = false) {
    val rtl = isRtl
    // Read here, not by the caller, so a move recomposes only this banner.
    val item = IconGrid.toldOver(items, LocalContext.current, card) ?: return
    KeyedContent(item, modifier, contentKey = { it.key }, transitionSpec = { fadeIn(Motion.fade(320)) togetherWith fadeOut(Motion.fade(220)) }, label = "grid-hero") { it ->
        val key = it.key
        val hero = rememberMade(key, io.github.zahakj.tandem.inside.GamePictures.revision, if (it.game == null) NewWrap.waits else null) { heroFor(it) }.takeUnless { _ -> NewWrap.hides(it.game) }
        // A console photo for a hero: the console at the end side, clear of the name at the start, on its colour.
        val subject = remember(key, hero, WebArt.revision) { WebArt.subjectBehind(it.platformId, it.style, hero) }
        // At the edge of the tiles whatever is here ends softly: a picture, and the plain color of what has none.
        val across = listOf(0f to 1f, 0.72f to 1f, 1f to 0f)
        val fade = when {
            !edge -> Modifier.fadeMask(listOf(0f to 1f, 0.6f to 0.9f, 1f to 0f), listOf(0f to 0.4f, 0.55f to 1f))
            beside -> Modifier.fadeMask(listOf(0f to 1f, 0.55f to 1f, 1f to 0.06f), if (rtl) across.map { (at, a) -> 1f - at to a }.reversed() else across)
            else -> Modifier.fadeMask(0f to 1f, 0.55f to 1f, 0.88f to 0.1f, 1f to 0f)
        }
        val ground = if (edge) fade else Modifier
        Box(Modifier.fillMaxSize()) {
            if (subject != null) {
                Box(Modifier.fillMaxSize().then(ground).background(Brush.linearGradient(listOf(Color.Transparent, it.color.copy(alpha = 0.55f)))))
                coil.compose.AsyncImage(
                    rememberSizedRequest(subject, 900), null,
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.45f).padding(vertical = 8.dp, horizontal = 30.dp).floating(key.hashCode(), bob = 3.dp, tilt = 0f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
            } else if (hero != null) {
                Box(Modifier.fillMaxSize().then(fade)) {
                    KenBurns(hero, Modifier.fillMaxSize(), moving = !edge && Store.settings.look.kenBurns)
                }
            } else {
                Box(Modifier.fillMaxSize().then(ground).background(Brush.linearGradient(listOf(it.color.copy(alpha = 0.5f), Color.Transparent))))
            }
            if (edge) EdgeWords(it, beside, Modifier.align(Alignment.BottomStart))
            else Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(if (subject != null) 0.55f else 1f).padding(start = 30.dp, bottom = 6.dp, end = 30.dp).riseIn(key, 0, 14.dp).floating(key.hashCode(), bob = 3.dp, tilt = 0f)) {
                // A quiet kicker in sentence case, not shouted capitals.
                Text(it.type, style = MaterialTheme.typography.labelLarge, color = (if (Themes.live.dark) Color.White else Palette.Text).copy(alpha = 0.72f), maxLines = 1)
                Text(nameOf(it.game, it.title), style = MaterialTheme.typography.displaySmall.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * One row of big icons (the 3DS HOME menu zoomed all the way in): the highlighted item's details fill the room above
 * the row: its kind, name, count or play time, and a small strip of its hero art fading in at the side. Each new item
 * rises in (Flair); everything steps aside while a popup, menu or move is on, like the name beside Pip does.
 */
@Composable
private fun RowDetails(items: List<GridItem>, card: Game?, pip: Boolean, modifier: Modifier) {
    // Read here, not by the caller, so a move recomposes only the details.
    val item = IconGrid.toldOver(items, LocalContext.current, card) ?: return
    val covered = Nav.route != Route.Home || Nav.overlayOpen || Layers.top != null || IconGrid.menu != null ||
        IconGrid.openFolder != null || IconGrid.adding || IconGrid.moving != null || FolderPopup.route != null || StartMenu.open
    val shown by animateFloatAsState(if (covered) 0f else 1f, Motion.fade(if (covered) 90 else 220), label = "row-details-alpha")
    val kenBurns = Store.settings.look.kenBurns
    BoxWithConstraints(modifier.graphicsLayer { alpha = shown }) {
        // A kind label on top when there is room for three lines; a larger name when there is room for two.
        val tall = maxHeight >= 84.dp
        val big = maxHeight >= 60.dp
        // The hero strip only where there is width to spare beside the name (not on the narrow bottom screen).
        val wide = maxWidth > 560.dp
        KeyedContent(
            item, Modifier.fillMaxSize(), contentKey = { it.key },
            transitionSpec = { fadeIn(Motion.fade(260)) togetherWith fadeOut(Motion.fade(140)) },
            label = "row-details",
        ) { it ->
            val key = it.key
            // Found off the main thread, so a press is never held up by it. A picture with see-through edges (a pack's
            // framed one) has nothing to fade into the wallpaper: as a strip it looked cut off.
            val found by produceState<File?>(null, key, io.github.zahakj.tandem.inside.GamePictures.revision, if (it.game == null) NewWrap.waits else null) {
                value = withContext(Dispatchers.IO) { heroFor(it)?.takeUnless { f -> io.github.zahakj.tandem.FileChecks.isCutout(f) } }
            }
            val hero = found.takeUnless { _ -> NewWrap.hides(it.game) }
            val line = rememberMade(key, io.github.zahakj.tandem.Lang.revision.intValue) {
                val played = it.games.sumOf { g -> g.meta.playSeconds }
                listOfNotNull(
                    it.detail.takeIf { d -> d.isNotBlank() && d != it.type },
                    if (played >= 60) Tx.s(R.string.grid_played_for, formatPlayLong(played)) else null,
                    // A system's blurb is its play time, which is there already.
                    it.blurb.takeIf { b -> b.isNotBlank() && (it.kind != TileKind.System || played < 60) },
                ).joinParts()
            }
            Box(Modifier.fillMaxSize()) {
                // The hero strip: the item's wide art, faded into the wallpaper on every side (no band, no frame).
                if (hero != null && wide) Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.42f)
                        .fadeMask(listOf(0f to 0f, 0.3f to 1f, 0.7f to 1f, 1f to 0f), listOf(0f to 0f, 0.45f to 0.85f, 1f to 0.35f)),
                ) { KenBurns(hero, Modifier.fillMaxSize(), moving = kenBurns) }
                Row(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth(if (hero != null && wide) 0.7f else 1f)
                        .padding(horizontal = 30.dp).riseIn(key, 0, 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pip) { Pip(if (big) 40.dp else 30.dp); Spacer(Modifier.width(12.dp)) }
                    Column(Modifier.weight(1f)) {
                        if (tall) Text(
                            it.type, style = MaterialTheme.typography.labelLarge.onArtInk(), color = Palette.Text.copy(alpha = 0.72f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            nameOf(it.game, it.title), style = (if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge).forNames().onArtInk(),
                            color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val sub = if (tall) line else listOf(it.type, line).filter { s -> s.isNotBlank() }.joinParts()
                        if (sub.isNotEmpty()) Text(
                            sub, style = MaterialTheme.typography.labelLarge.onArtInk(),
                            color = if (tall) Palette.Muted else lerp(it.color, Palette.Text, 0.45f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** The best wide picture for a tile: the pack's hero, a game's own hero, or one from the games inside. */
fun heroFor(item: GridItem): File? {
    if (FolderLooks.decidesHero(item)) return FolderLooks.hero(item)
    item.platformId?.let { id -> IconPacks.systemHero(id)?.let { return it } }
    item.collectionId?.let { id -> IconPacks.collectionHero(id)?.let { return it } }
    IconPacks.folderHero(item.packNames)?.let { return it }
    // A present's own tile is under paper; anything else shows another game's.
    val ordered = (if (item.game != null) item.games else NewWrap.told(item.games)).byOnceDescending { it.meta.lastPlayed }
    for (g in ordered.take(40)) {
        val lib = Libraries.of(g) ?: continue
        (lib.hero(g) ?: lib.screenshot(g))?.let { return it }
    }
    return null
}

/** No tiles at all: say what to do. */
@Composable
private fun EmptyGrid(allHidden: Boolean) {
    val ctx = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Pip(84.dp, mood = 2)
        Spacer(Modifier.height(8.dp))
        Text(Tx.s(if (allHidden) R.string.grid_empty_title else R.string.grid_pick_none), style = MaterialTheme.typography.titleLarge)
        Text(
            Tx.s(if (allHidden) R.string.grid_empty_help else R.string.grid_no_games_help),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        val pick = rememberGameFolderPicker()
        PillButton(
            when {
                LibraryScan.scanning -> Tx.s(R.string.grid_form_looking)
                allHidden -> Tx.s(R.string.grid_rescan)
                else -> Tx.s(R.string.grid_pick_games_folder)
            },
            Palette.Mint, Modifier.takesFocus(Route.Home.key, "empty:rescan", true),
        ) { if (allHidden) LibraryScan.rescan(ctx) else pick() }
    }
}

// --- One icon --------------------------------------------------------------------------------------------------

/**
 * A square icon. Highlighted, it grows a little, lifts with a glow in its own colour and gets a light outline a
 * few dp outside its edge (all drawn in layers, so focus changes never recompose the art). Being moved, it wobbles.
 */
@Composable
internal fun IconTile(
    item: GridItem,
    tile: Dp,
    corner: Dp,
    /** Where it sits, for whether its name shows under it (Titles: Game titles and Icon names). */
    titles: TitleSpot,
    modifier: Modifier = Modifier,
    moving: Boolean = false,
    /** Marked for a bulk action (GridSelect.kt): a check badge, and the tile sits a little smaller. */
    marked: Boolean = false,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    /** A long A (or a long press on the screen); null: a long press is a plain one. */
    onLongClick: (() -> Unit)? = null,
    /** On a grid that takes drags (GridDrag.kt): the home grid ("" ) or that folder's id; null: no dragging. */
    dragGrid: String? = null,
    /** Lines for the name under it (big tiles in a folder get two). */
    labelLines: Int = 1,
    /** The grid's travelling highlight (TravelRing.kt), drawing this tile's ring when it has the highlight; null: its own. */
    travel: TravelRing? = null,
    /** Off: no name under it even where names show (the one-row view says the chosen one's itself). */
    named: Boolean = true,
    /** Cells it covers on the home grid (GridSizes): bigger than one, it draws over the cells beside it as a big tile. */
    span: io.github.zahakj.tandem.data.GridSpan = io.github.zahakj.tandem.data.GridSpan.ONE,
    /** One cell's height (the tile and its label room), the gap between cells and the label room under the last row. */
    cellH: Dp = tile, gap: Dp = 0.dp, labelRoom: Dp = 0.dp,
    /** How far it moves over while it is in hand, to the right when positive ([LiftLean]). */
    lean: Dp = 0.dp,
    /** On the home: whether it is drawn at its size can be asked (SizeWatch.kt). */
    seen: SizeWatch.Seen? = null,
) {
    val big = bigTile(item, span)
    val bigW = tile * span.w + gap * (span.w - 1)
    val bigH = if (big) cellH * span.h + gap * (span.h - 1) - labelRoom else tile
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Its look only, and its ring.
    val leaves = rememberPageLeaves()
    val lit = staysLit(focused, leaves)
    // Being moved, a tile shows its own ring: the travelling one stays out of the way.
    val travelRing = travel?.takeIf { !moving }
    val press = remember { TilePress() }
    val pressed = press.pressed
    val theme = Themes.live
    val dragFrom = dragGrid?.ifEmpty { null }
    // Only the tile being dragged and the one under it recompose as a drag goes on.
    val lifted by remember(item.key, dragGrid) { androidx.compose.runtime.derivedStateOf { dragGrid != null && GridDrag.lifted(item.key) } }
    val dropHere by remember(item.key, dragGrid) { androidx.compose.runtime.derivedStateOf { if (dragGrid == null) 0 else GridDrag.hover(dragFrom, item.key) } }
    // A theme's hover scale of 1.0 means no grow at all; Tandem's themes grow a little.
    val grow = theme.focusScale.coerceIn(1f, 1.12f).let { if (big) 1f + (it - 1f) * 0.4f else it }
    val shrink = if (marked) 0.9f else 1f
    // A held direction passes over it: only the ring moves on, the tile stays as it is. The one it stops on grows.
    var passing by remember { mutableStateOf(false) }
    if (passing) LaunchedEffect(Unit) {
        kotlinx.coroutines.withTimeoutOrNull(RestMs) { androidx.compose.runtime.snapshotFlow { io.github.zahakj.tandem.Selection.held }.first { !it } }
        passing = false
        travelRing?.rest(item.key)
    }
    val scale = animateFloatAsState(
        when {
            moving -> grow + 0.12f
            dropHere == 2 -> grow + 0.1f
            dropHere == 1 -> grow
            lit && !passing -> grow * shrink
            else -> shrink
        },
        Motion.lit(lit && !moving && dropHere == 0, Motion.focus()), label = "tile-scale",
    )
    // Pressed it gives way, held on it goes a little further until it comes up in the hand (LongPressMs), let go it springs back.
    val down = pressed && !moving && dropHere == 0 && !Motion.still
    var deep by remember { mutableStateOf(false) }
    if (down && onLongClick != null) LaunchedEffect(Unit) {
        try { kotlinx.coroutines.delay(DeepAfterMs); deep = true; kotlinx.coroutines.awaitCancellation() } finally { deep = false }
    }
    val sink = animateFloatAsState(
        if (!down) 0f else if (deep) DeepSink else 1f,
        if (down && deep) Motion.timed((LongPressMs - DeepAfterMs).toInt(), easing = androidx.compose.animation.core.LinearEasing) else Motion.press(down), label = "tile-press",
    )
    // How much smaller than it is otherwise. A big one gives less: the same share of it would be a long way.
    val dip = { 1f + ((if (big) 0.98f else 0.955f) * shrink / scale.value - 1f) * sink.value }
    // Its own ring goes by the lift too: that one shows on every tile passed.
    val lift = animateFloatAsState(if (lit && !(passing && travelRing != null) || moving || dropHere > 0) 1f else 0f, Motion.lit(lit && !moving, Motion.focus()), label = "tile-lift")
    val ghost by animateFloatAsState(if (lifted) 0.28f else 1f, Motion.fade(140), label = "tile-ghost")
    // Being moved, it rises off the grid (bigger, higher, a deeper shadow) and glides from slot to slot.
    val raise = animateFloatAsState(if (moving) 1f else 0f, Motion.move(), label = "tile-raise")
    val wobble = rememberWobble(moving)
    val risePx = with(LocalDensity.current) { 7.dp.toPx() }
    // The highlight style, on the grid once one has been chosen (Look.gridHighlight), each told apart at a glance and
    // in a still: Glow has a halo of the ring's colour round the ring, Outline the ring alone, Lift a step up with
    // its ring, Pulse a second ring that beats out from the first. A home from before looks as ever.
    val highlight = if (Store.settings.look.gridHighlight) theme.highlight else null
    val stepPx = with(LocalDensity.current) { (if (highlight == HighlightStyle.Lift) 6.dp else 0.dp).toPx() }
    val breathes = rememberAmbient(lit && highlight == HighlightStyle.Pulse && theme.animation != AnimationStyle.Off)
    val glow = Palette.highlightFor(tileColor(item))
    val ring = ringFor(glow, Themes.live, 0.62f)
    // A designed folder may be a rounded square or a circle instead of the theme's shape (FolderLooks.kt).
    val shape = if (big) rounded(corner) else FolderLooks.shape(item.style, tile, corner)
    val density = LocalDensity.current
    // The theme's highlight thickness (4 by default gives 3 dp; a thickness below 1 gives a finer ring).
    val ringW = with(density) { (theme.highlightThickness * 0.75f).coerceIn(1.2f, 6f).dp.toPx() }
    val ringGap = with(density) { 3.5.dp.toPx() }
    val cornerPx = with(density) { (if (big) corner else FolderLooks.cornerOf(item.style, tile, corner)).toPx() }
    val glowDp = when (highlight) { HighlightStyle.Outline -> 0f; HighlightStyle.Lift -> 26f; else -> 16f }
    // With the travelling highlight the tile it lands on rises a little too, and tells the ring where it sits (its
    // box before it grows; the ring grows with it).
    val hopPx = with(density) { 3.dp.toPx() }
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    // Whether it has the highlight as of now: [focused] says so a frame late, and an icon that lost it and moved in that
    // frame (a widget added above it) called the ring back, so there were two highlights.
    val has = remember { booleanArrayOf(false) }
    // Left with its page: the ring goes once the page has, unless the highlight is back by then.
    val ringWaits = remember { booleanArrayOf(false) }
    LaunchedEffect(lit) { if (!lit && ringWaits[0]) { ringWaits[0] = false; if (!has[0]) travelRing?.leave(item.key) } }
    if (seen != null) androidx.compose.runtime.DisposableEffect(seen, scale, lift, raise) {
        val says = { "grown %.2f, lifted %.2f".format(java.util.Locale.ROOT, scale.value, lift.value) }
        seen.raised = { raise.value }
        seen.layers += says
        onDispose { seen.layers -= says }
    }
    fun reportRing() {
        val r = travelRing ?: return
        val c = place[0]?.takeIf { it.isAttached } ?: return
        // A lifted tile takes the ring up with it.
        r.report(item.key, c, cornerPx, ring, ringW, hopPx + stepPx, grow, passing, dip)
    }
    Column(
        (if (big) modifier.spill(tile, cellH, bigW, bigH) else modifier.width(tile)).graphicsLayer { alpha = ghost },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            (if (big) Modifier.size(bigW, bigH) else Modifier.size(tile))
                .liftOrigin(FolderLooks.cornerOf(item.style, tile, corner) / tile)
                .then(if (dragGrid != null) Modifier.gridTouch(item.key, dragFrom, item, span.takeIf { big }) else Modifier.touchEntry())
                .then(if (dragGrid != null) Modifier.dwellRing(dragFrom, item.key) else Modifier)
                .onFocusChanged {
                    has[0] = it.isFocused
                    seen?.lit = it.isFocused
                    if (passing != it.isFocused) passing = it.isFocused && io.github.zahakj.tandem.Selection.held
                    if (it.isFocused) { ringWaits[0] = false; IconGrid.liftTile = tile; IconGrid.liftCorner = corner; onFocus(); Sounds.landed(); reportRing() }
                    else { press.pressed = false; if (leaves()) ringWaits[0] = true else travelRing?.leave(item.key) }
                }
                .then(if (travelRing == null) Modifier else Modifier.onGloballyPositioned { place[0] = it; if (has[0]) reportRing() })
                .focusable(interactionSource = interaction)
                .onKeyEvent { e -> tileKey(e, press, onClick, onLongClick) }
                .pointerInput(onClick, onLongClick) {
                    detectTapGestures(
                        onPress = { press.pressed = true; tryAwaitRelease(); press.pressed = false },
                        onTap = { PageFrom.pressed(place[0]); onClick(); if (IconGrid.selecting == null) Sounds.select() },
                    )
                }
                .graphicsLayer {
                    scaleX = scale.value * dip(); scaleY = scaleX
                    translationY = -risePx * raise.value - (if (travelRing != null) hopPx * lift.value else 0f) - stepPx * lift.value
                    val end = if (focused) RowEnd.lean(density.density) else Offset.Zero
                    translationX = lean.toPx() * raise.value + end.x
                    translationY += end.y
                    rotationZ = wobble.value * 2.4f
                }
                .drawnTile(item.key)
                .sized(seen)
                .drawWithCache {
                    val stroke = Stroke(ringW)
                    val inflate = ringGap + ringW / 2f
                    val topLeft = Offset(-inflate, -inflate)
                    val ringSize = Size(size.width + inflate * 2, size.height + inflate * 2)
                    val radius = CornerRadius(cornerPx + inflate)
                    val own = travelRing == null
                    // The halo: bands of the ring's colour, each fainter than the one inside it. The second ring: finer.
                    val band = 2.6.dp.toPx()
                    val bandStroke = Stroke(band)
                    val beat = Stroke(ringW * 0.6f)
                    val beatReach = 7.dp.toPx()
                    onDrawWithContent {
                        drawContent()
                        val l = lift.value.coerceAtMost(1f)
                        if (l <= 0.01f) return@onDrawWithContent
                        if (own) drawRoundRect(ring, topLeft, ringSize, radius, alpha = l, style = stroke)
                        val past = inflate + ringW / 2f
                        if (highlight == HighlightStyle.Glow) for (i in 0 until 6) {
                            val o = past + band * (i + 0.5f)
                            val fade = 1f - i / 6f
                            drawRoundRect(ring, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(cornerPx + o), alpha = l * 0.42f * fade * fade, style = bandStroke)
                        }
                        if (highlight == HighlightStyle.Pulse) {
                            // Still (animations off, reduced or minimal) it rests half way out.
                            val p = if (breathes) Ambient.pingPong(850) else 0.5f
                            val o = past + ringW + beatReach * p
                            drawRoundRect(ring, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(cornerPx + o), alpha = l * (0.85f - 0.5f * p), style = beat)
                        }
                    }
                },
        ) {
            // The glow only outside the tile, so art with see-through parts doesn't show it inside (issue #56).
            val free = TileFaces.isFree(item)
            TileFace(
                item, if (big) bigW else tile, if (big) bigH else tile, tile, if (big) corner else FolderLooks.cornerOf(item.style, tile, corner),
                // A free picture has no edge for the glow to follow.
                (if (free) Modifier else Modifier.outerShadow(shape, { (lift.value * (1f - 0.5f * sink.value.coerceIn(0f, 1f)) + raise.value * 1.2f) * glowDp * density.density * (if (breathes) 0.3f + 0.7f * Ambient.pingPong(850) else 1f) }, glow.copy(alpha = 0.5f), glow)),
                big = big, dims = true, lit = { lift.value },
            )
            if (item.kind == TileKind.Now) NowBadge(Modifier.align(Alignment.BottomEnd).padding(tile * 0.06f))
            if (item.hidden) HiddenBadge(Modifier.align(Alignment.TopStart))
            // Inside the tile's own corner, so nothing around it can clip it.
            if (marked) CheckBadge((tile * 0.3f).coerceIn(18.dp, 30.dp), Modifier.align(Alignment.TopEnd).padding(tile * 0.04f))
        }
        if (!big && named && Titles.under(titles)) {
            val dim = if (item.hidden) Modifier.graphicsLayer { alpha = HiddenAlpha } else Modifier
            // In a picker a long word is set smaller before it is cut.
            if (labelLines > 1) Box(Modifier.width(tile + 12.dp).padding(top = 4.dp).then(dim).then(if (titles == TitleSpot.Picker || ScreenRoles.alone) Modifier.graphicsLayer { translationY = 8.dp.toPx() * lift.value } else Modifier), contentAlignment = Alignment.TopCenter) {
                ShrinkText(nameOf(item.game, item.title), MaterialTheme.typography.labelMedium.forNames(), maxLines = labelLines, minScale = 0.7f, color = Palette.Text, textAlign = TextAlign.Center)
            }
            else Text(
                nameOf(item.game, item.title),
                // The highlighted tile's name in a picker steps down with it, clear of its ring.
                Modifier.width(tile + 12.dp).padding(top = 4.dp).then(dim).then(if (titles == TitleSpot.Picker) Modifier.graphicsLayer { translationY = 8.dp.toPx() * lift.value } else Modifier),
                style = MaterialTheme.typography.labelMedium.forNames(),
                color = Palette.Text, maxLines = labelLines, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

/** How long the highlight stays on a tile, a direction still held, before that tile grows as one it was stopped on. */
private const val RestMs = 120L

/** How long A is held for a long press (lifting a grid tile to move it). */
private const val LongPressMs = 380L

/** A press longer than a tap: from here the tile sinks on towards [DeepSink], so a hold can be seen counting. */
private const val DeepAfterMs = 120L
private const val DeepSink = 1.17f

private val longPressHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

/** A tile's press: shown pressed while A is down; [long] once a long press fired, so its release does nothing. */
internal class TilePress {
    var pressed by mutableStateOf(false)
    var long = false
    /** Fires the long press on time, not at the first key repeat (which comes later). */
    var timer: Runnable? = null

    /** How far (0..1) what it is on gives way, for a layout that draws its item itself: its size is [dip] of this. */
    @Composable
    fun sink(): State<Float> {
        val down = pressed && !Motion.still
        return animateFloatAsState(if (down) 1f else 0f, Motion.press(down), label = "layout-press")
    }
}

/** The size of what is pressed, as a share of its own: the same give in every layout as on the grid. */
internal fun dip(sink: Float): Float = 1f - 0.045f * sink

/**
 * A on a tile: only a release after a press on the same tile counts (like [FocusCard]). With [onLong], holding it
 * [LongPressMs] runs that instead: at once while it is held (key repeats), or on the release.
 */
internal fun tileKey(e: KeyEvent, p: TilePress, onClick: () -> Unit, onLong: (() -> Unit)?): Boolean {
    val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
    if (!select) return false
    val ne = e.nativeKeyEvent
    val held = ne.eventTime - ne.downTime
    if (e.type == KeyEventType.KeyDown) {
        if (ne.repeatCount == 0) {
            p.pressed = true; p.long = false
            Sounds.press()
            p.timer?.let(longPressHandler::removeCallbacks)
            val stands = pressStands()
            p.timer = if (onLong == null) null else Runnable { if (p.pressed && !p.long && stands()) { p.long = true; p.pressed = false; onLong() } }
                .also { longPressHandler.postDelayed(it, LongPressMs) }
        }
        else if (onLong != null && p.pressed && !p.long && held >= LongPressMs) { p.long = true; p.pressed = false; onLong() }
        return true
    }
    if (e.type != KeyEventType.KeyUp) return true
    p.timer?.let(longPressHandler::removeCallbacks)
    p.timer = null
    val was = p.pressed
    p.pressed = false
    if (p.long) { p.long = false; return true }
    if (!was) return true
    if (onLong != null && held >= LongPressMs) onLong()
    else { PageFrom.pressed(); onClick(); if (IconGrid.selecting == null) Sounds.select() }
    return true
}

/** A select key on a tile: only a release after a press on the same tile counts (like [FocusCard]). */
internal fun selectKey(e: KeyEvent, pressed: () -> Boolean, setPressed: (Boolean) -> Unit, onClick: () -> Unit): Boolean {
    val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
    if (!select) return false
    val was = pressed()
    setPressed(e.type == KeyEventType.KeyDown)
    if (e.type == KeyEventType.KeyUp && was) { onClick(); Sounds.select() }
    return true
}

@Composable
private fun NowBadge(modifier: Modifier) {
    Row(
        modifier.clip(MarkShape).background(Palette.NightDeep.copy(alpha = 0.82f)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.Mint))
        Spacer(Modifier.width(4.dp))
        Text(Tx.s(R.string.grid_running_badge), style = MaterialTheme.typography.labelSmall, color = Palette.Mint, maxLines = 1)
    }
}

// --- Moving tiles ----------------------------------------------------------------------------------------------

/** Starts moving [key] through [current], the slots it sits in as they show now (with gaps). */
internal fun startMove(key: String, folder: String?, current: List<String>, announce: Boolean = true) {
    if (key == "now") { Toasts.show(Tx.s(R.string.grid_move_now_playing)); return }
    folder?.let { IconGridStore.folder(it) }?.takeIf { it.sort != io.github.zahakj.tandem.data.FolderSort.MANUAL }?.let {
        Toasts.show(Tx.s(R.string.grid_move_sorted, io.github.zahakj.tandem.data.FolderSort.label(it.sort))); return
    }
    IconGrid.selecting = null
    IconGrid.moving = MovingTile(key, folder, mutableStateListOf<String>().apply { addAll(current) }, current).apply {
        lanes = (if (folder == null) IconGrid.home else IconGrid.folderShown)?.lanes ?: 0
    }
    if (announce) Toasts.show(Tx.s(if (GridWidgets.idOf(key) != null) R.string.grid_move_how_widget else R.string.grid_move_how))
}

/**
 * Y held on a tile: it lifts off the grid (the move hints show what each button does) with a fuller buzz than a
 * highlight move.
 */
internal fun pickUp(key: String, folder: String?, current: List<String>) {
    startMove(key, folder, current, announce = false)
    if (IconGrid.moving?.key != key) return
    Feel.thump()
    Sounds.select()
}

/**
 * A held on a tile: it lifts into move mode with a buzz, like Y held. The D-pad moves it; letting go of A once it has
 * moved drops it (let go at once and it stays up: A drops it, B puts it back).
 */
internal fun holdLift(key: String, folder: String?, current: List<String>) {
    if (!grabbable(key)) return
    pickUp(key, folder, current)
    IconGrid.moving?.takeIf { it.key == key }?.heldA = true
    if (IconGrid.moving?.key == key) LiftRelease.pending = true
}

/** Something Y held can pick up: a tile, not an empty spot, a widget's other cells, Now playing or the Resume page. */
internal fun grabbable(key: String): Boolean =
    !isGapKey(key) && !isCoveredKey(key) && key != "now" && key != HomeExtras.RESUME && !key.startsWith("recent:")

/**
 * Whether holding Y would pick something up right now: a tile highlighted on the home grid or in an open folder's grid
 * (sorted folders keep their own order), with nothing open over it. Read on each press of the button (Chords): only
 * then does Y wait for its release instead of acting on the way down.
 */
internal fun gridCanGrab(): Boolean = grabTarget() != null

/**
 * The tile Y would pick up shows its menu on the way down: a card beside it, that the pick-up can take back. A whole
 * screen (a system's or a folder's Edit) waits for the release.
 */
internal fun menuOnPress(): Boolean = grabTarget()?.let { !IconGrid.straightToEdit(it, IconGrid.openFolder) } == true

/** The highlighted tile, where holding Y picks it up; null anywhere else. */
private fun grabTarget(): String? {
    if (IconGrid.composed == 0 || IconGrid.menu != null || IconGrid.moving != null || IconGrid.selecting != null) return null
    if (IconGrid.adding || IconGrid.pickingGames != null || TileEditor.target != null || FolderDesign.key != null) return null
    // A page over the home has Y to itself.
    if (Places.open) return null
    val folder = IconGrid.openFolder
    // An open folder is a panel itself.
    if (Nav.route != Route.Home || Nav.hasOverlay(ignoredPanels = if (folder != null) 1 else 0) || TextEntry.request != null || StartMenu.open) return null
    if (folder != null) {
        val f = IconGridStore.folder(folder) ?: return null
        if (f.sort != FolderSort.MANUAL || f.shownView() != FolderViews.GRID) return null
        val at = FocusMemory.get(IconGrid.folderRoute(folder)) ?: return null
        return at.takeIf { grabbable(at) && IconGrid.folderShown?.present?.contains(at) == true }
    }
    if (FolderPopup.route != null || Layers.top != null || Panels.focusedApp != null) return null
    val at = FocusMemory.get(Route.Home.key) ?: return null
    return at.takeIf { grabbable(at) && at in IconGrid.homeTiles }
}

/** A tile being moved sways a little, like an app icon waiting to be put down. 0 when still (or motion is reduced). */
@Composable
private fun rememberWobble(on: Boolean): androidx.compose.runtime.State<Float> {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    // Rests once Tandem has settled too (a tile left carried with nobody there).
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion || Ambient.settled
    LaunchedEffect(on, still) {
        if (!on || still) { a.animateTo(0f, tween(140)); return@LaunchedEffect }
        a.animateTo(1f, tween(110))
        while (true) {
            a.animateTo(-1f, tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            a.animateTo(1f, tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }
    return a.asState()
}

/**
 * A tile opens unless one is moving; while one is carried, folders still open, to paste into them (a carried folder
 * only into folders it fits in: never itself or one inside it).
 */
internal fun canOpen(item: GridItem): Boolean {
    val mv = IconGrid.moving ?: return true
    val into = item.folderId ?: return false
    return mv.carried && item.kind == TileKind.Folder && GridWidgets.idOf(mv.key) == null &&
        (!mv.key.startsWith("folder:") || io.github.zahakj.tandem.data.GridTree.canNest(IconGridStore.config, mv.key, into))
}

/** A drops the moving tile: its slots are saved as they show, placed for [lanes] (and a resized widget's new size). */
private fun dropMove(lanes: Int) {
    val mv = IconGrid.moving ?: return
    if (dropMoveIntoFolder(mv)) return
    val order = mv.order.toList()
    val span = mv.span
    val name = IconGrid.menuData?.first?.item(mv.key)?.let { NewWrap.name(it.game, it.title) }
    val moved = GridSlots.trim(order) != GridSlots.trim(mv.original) || span != null
    // It already sits where it is dropped: no placement glide replays the move.
    GridDrag.landing = GridDrag.Landing(mv.key, null, 1f)
    IconGrid.moving = null
    Feel.thump()
    if (!moved) { Sounds.select(); return }
    val label = when {
        span != null && name != null -> Tx.s(R.string.grid_move_resized, name)
        span != null -> Tx.s(R.string.grid_move_resized_it)
        name != null -> Tx.s(R.string.grid_drag_moved, name)
        else -> Tx.s(R.string.grid_drag_moved_it)
    }
    GridUndoUi.run(label) {
        when {
            mv.folder != null -> IconGridStore.setFolderItems(mv.folder, order, lanes)
            span != null -> {
                IconGridStore.setSpan(mv.key, span, order, lanes)
                GridWidgets.idOf(mv.key)?.let { Widgets.setSize(it, GridWidgets.sizeFor(span)) }
            }
            else -> IconGridStore.setSlots(order, lanes)
        }
    }
    Sounds.select()
}

private fun cancelMove() {
    IconGrid.moving = null
    Nav.focusTick++
}

/** B, a tap away from the tile, or 60 s without input: the moving tile goes back where it was. */
internal fun cancelMoveNow() {
    if (IconGrid.moving == null) return
    cancelMove()
    Sounds.back()
}

/** A tap on the moving tile: dropped where it is, on whichever grid it is moving in. */
internal fun dropMoveNow() {
    val mv = IconGrid.moving ?: return
    val lanes = (if (mv.folder == null) IconGrid.home?.lanes else IconGrid.folderShown?.takeIf { IconGrid.openFolder == mv.folder }?.lanes) ?: return cancelMoveNow()
    dropMove(lanes)
    Nav.focusTick++
}

/**
 * L1 / R1 while moving: the tile goes a screen along (or back), a slot at a time so it hops widgets and keeps its
 * row. [lines]: lines on a screen.
 */
internal fun moveTilePage(dir: Int, lines: Int) {
    val mv = IconGrid.moving?.takeIf { !it.carried } ?: return
    val home = mv.folder == null
    val shown = (if (home) IconGrid.home else IconGrid.folderShown) ?: return
    val ext = if (!home) emptyMap() else {
        val own = mv.span?.let { GridSlots.extent(it, IconGrid.vertical) }
        if (own != null) shown.ext + (mv.key to own) else shown.ext
    }
    if (!stepMoving(mv, shown.lanes, ext, dir, 0, if (home) shown.page else 0, lines)) { Sounds.error(); return }
    Sounds.page()
}

/** The moving tile [times] cells along from where the D-pad has it, swapped with what is there (GridSlots.swapStep). */
private fun stepMoving(mv: MovingTile, lanes: Int, ext: Map<String, GridSlots.Extent>, dLine: Int, dLane: Int, page: Int, times: Int = 1): Boolean {
    if (mv.lanes == 0) mv.lanes = lanes
    else if (mv.lanes != lanes) {
        // The grid laid itself out again meanwhile: swap in the slots as they show now, not in the old lanes.
        mv.base = GridSlots.relayout(mv.order.toList(), mv.lanes, lanes, ext, page)
        mv.cursor = -1
        mv.lanes = lanes
    }
    val present = (if (mv.folder == null) IconGrid.home else IconGrid.folderShown)?.present
    val (cell, order) = GridSlots.swapStep(mv.base, lanes, ext, mv.key, mv.cursor, dLine, dLane, times, present, page) ?: return false
    mv.cursor = cell
    // Resting here a moment arms a folder (GridDrop): the ring fills on the moving tile; moving on starts over.
    val on = mv.base.getOrNull(cell)?.takeIf { it.isNotEmpty() && it != mv.key && (present == null || it in present) }
    mv.dwellKey = on
    mv.dwellAct = on?.let {
        val held = io.github.zahakj.tandem.data.GridDrop.Held(mv.key, GridWidgets.idOf(mv.key) != null, io.github.zahakj.tandem.data.GridTree.folderId(mv.key) != null)
        io.github.zahakj.tandem.data.GridDrop.dwellAction(held, GridDrag.targetOf(mv.key, it, mv.folder))
    }
    mv.dwellSince = android.os.SystemClock.uptimeMillis()
    mv.dwell = 0f
    mv.armed = false
    mv.order.clear()
    mv.order.addAll(order)
    return true
}

/**
 * D-pad while moving: the tile steps one slot that way, trading places with what is there (an empty spot, so gaps
 * stay where they are), hopping over a widget in the way. A widget steps one cell, and the tiles in the cells it
 * takes fill the ones it leaves (GridSlots.step). Rows and columns are kept; it can go on past the last tile, over
 * the whole empty canvas. [lanes]: rows of a sideways grid, columns of an up-and-down one; [page]: columns a page.
 */
private fun handleMoveKey(e: KeyEvent, lanes: Int, vertical: Boolean, page: Int = 0): Boolean {
    val mv = IconGrid.moving ?: return false
    // B on the grid itself, so it cancels even when Back never reaches the activity (a touch on the other screen
    // can give that screen's window the keys). Carrying with a folder open, B goes up a level there instead.
    if (e.key == Key.Back || e.key == Key.Escape || e.key == Key.ButtonB) {
        if (mv.carried && IconGrid.openFolder != null) return false
        if (e.type == KeyEventType.KeyUp) cancelMoveNow()
        return true
    }
    if (mv.carried) return false
    val select =e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
    if (select) {
        when {
            // The release of the A that lifted it (held): dropped only once it has gone somewhere, else it stays up.
            e.type == KeyEventType.KeyUp && mv.heldA -> {
                mv.heldA = false
                if (GridSlots.trim(mv.order.toList()) != GridSlots.trim(mv.original)) { dropMove(lanes); Nav.focusTick++ }
            }
            e.type == KeyEventType.KeyUp -> dropMove(lanes)
            e.nativeKeyEvent.repeatCount == 0 -> mv.heldA = false
        }
        return true
    }
    val (dLine, dLane) = when (e.key) {
        // Sideways the way the arrow points: the grid runs from the right in right to left (Rtl.kt).
        Key.DirectionLeft, Key.DirectionRight -> e.sideStep().let { s -> if (vertical) 0 to s else s to 0 }
        Key.DirectionUp -> if (vertical) -1 to 0 else 0 to -1
        Key.DirectionDown -> if (vertical) 1 to 0 else 0 to 1
        else -> return false
    }
    if (e.type != KeyEventType.KeyDown) return true
    // Widgets only live on the home grid; inside a folder every tile is one cell.
    val ext = if (mv.folder != null) emptyMap() else {
        val shown = IconGrid.home?.ext.orEmpty()
        val own = mv.span?.let { GridSlots.extent(it, vertical) }
        if (own != null) shown + (mv.key to own) else shown
    }
    if (stepMoving(mv, lanes, ext, dLine, dLane, page)) Sounds.move()
    return true
}

/**
 * The D-pad on a grid of slots, worked out from the slots (GridSlots.stepFocus) instead of Compose's nearest-item
 * search, which could slip to the row above or below over gaps, widgets and pages when moving fast. Each cell gets
 * a requester; [item] / [cell]: what has focus and the cell the D-pad came in on (a widget covers several).
 *
 * [want] is the slot the highlight is on or on its way to (-2: the wide card, -3: the widgets row), which the grid's
 * scrolling follows (FollowSlots); [pending] the tile the D-pad moved to that isn't laid out yet: it takes the focus
 * as soon as it is. [lastEvent]: the key event handled last, so a held D-pad's repeat handed over more than once (the
 * activity's speed-up, MainActivity) still moves one slot: a grid steps at the steady key repeat rate.
 */
internal class SlotFocus {
    private val requesters = HashMap<String, androidx.compose.ui.focus.FocusRequester>()
    var item = -1
    var cell = -1
    var want by androidx.compose.runtime.mutableIntStateOf(-1)
    var pending by mutableStateOf<String?>(null)
    var lastEvent: Any? = null
    var lastStamp = 0L
    /** When [pending] was set (the key press's own time), and the [want] whose glide has ended, whether it got there or not. */
    var pendingAt = 0L
    var endedFor = -1

    fun requester(key: String) = requesters.getOrPut(key) { androidx.compose.ui.focus.FocusRequester() }

    /** Slot [index] ([key]) took the focus, however it got there. */
    fun landed(key: String, index: Int) {
        want = index
        if (pending == key) pending = null
    }

    /** The focus went somewhere other than a slot ([CARD], [WIDGETS]): nothing is waiting any more. */
    fun left(to: Int) {
        want = to
        pending = null
    }

    companion object {
        const val CARD = -2
        const val WIDGETS = -3
    }
}

/** Gives grid cell [key] (slot [index]) its requester for [SlotFocus], and tells it when the focus lands there. */
internal fun Modifier.slotFocus(nav: SlotFocus, key: String, index: Int): Modifier =
    this.then(Modifier.focusRequester(nav.requester(key))).onFocusChanged { if (it.hasFocus) nav.landed(key, index) }

/** True when the item with [key] is laid out in this grid now (on screen, or partly), so it can take the focus. */
internal fun LazyGridState.places(key: String): Boolean = layoutInfo.visibleItemsInfo.any { it.key == key }

/**
 * A D-pad press on a grid with [keys] in its slots ([owners]: who covers each cell; [lanes]: rows of a sideways grid,
 * columns of an up-and-down one): one cell along the same row or column, every press and every key repeat. False
 * at the grid's edge, so focus can leave it (the dock, the strip, the Resume page). [placed]: that slot's tile is laid
 * out now and can take the focus at once; otherwise it waits as [SlotFocus.pending] while the grid glides to it.
 */
internal fun slotKey(
    e: KeyEvent, nav: SlotFocus, route: String, keys: List<String>, owners: IntArray, lanes: Int, vertical: Boolean,
    placed: (String) -> Boolean,
): Boolean {
    // B with tiles marked clears the marks here too, whichever window the keys reach (see handleMoveKey).
    if ((e.key == Key.Back || e.key == Key.ButtonB) && IconGrid.selecting != null && IconGrid.moving == null && IconGrid.menu == null) {
        if (e.type == KeyEventType.KeyUp) GridSelect.clear()
        return true
    }
    if (e.type != KeyEventType.KeyDown) return false
    val (dLine, dLane) = when (e.key) {
        // Sideways the way the arrow points: the grid runs from the right in right to left (Rtl.kt).
        Key.DirectionLeft, Key.DirectionRight -> e.sideStep().let { s -> if (vertical) 0 to s else s to 0 }
        Key.DirectionUp -> if (vertical) -1 to 0 else 0 to -1
        Key.DirectionDown -> if (vertical) 1 to 0 else 0 to 1
        else -> return false
    }
    // The same repeat handed over again (a held D-pad speeds up elsewhere): one step per repeat here, steady.
    // (The same object with the same time and count: a pooled event reused for the next repeat differs.)
    val native = e.nativeKeyEvent
    val stamp = native.eventTime * 1000 + native.repeatCount.coerceAtMost(999)
    if (native === nav.lastEvent && stamp == nav.lastStamp) return true
    nav.lastEvent = native
    nav.lastStamp = stamp
    val cur = keys.indexOf(FocusMemory.get(route))
    if (cur < 0) return false
    // Held, it waits for the tile it is on its way to: with the grid's rows slower to come than the repeats, the grid
    // glided on after a highlight nobody saw, and took the tile that still had it off the screen.
    val held = native.repeatCount > 0
    if (held && nav.pending?.let { GridFollow.waits(it in keys, placed(it), nav.endedFor == nav.want, native.eventTime - nav.pendingAt) } == true) return true
    val from = if (nav.item == cur && nav.cell >= 0) nav.cell else cur
    val move = SlotNav.next(keys.size, owners, lanes, cur, from, dLine, dLane, waiting = nav.pending != null)
    if (move == SlotMove.Wait || move == SlotMove.Stay) return true
    if (move !is SlotMove.To) {
        if (route == Route.Home.key) {
            IconGrid.leftFrom = keys[cur]
            // Towards the dock: straight to it (the last icon used there, or the middle one). Left to focus search, a
            // tall card beside the grid (the Continue card) could win and the dock could never be reached.
            // The grid's dock is always under it (Dock on top is the shelves' and the carousel's).
            val toDock = Key.DirectionDown
            val dock = IconGrid.dockKeys
            if (e.key == toDock && dock.isNotEmpty()) {
                val k = IconGrid.lastDock?.takeIf { it in dock } ?: dock[dock.size / 2]
                // Focused directly: a focus hand-back (Nav.focusTick) would let the Continue card take it first.
                if (PageFocus.request(route, k)) { FocusMemory.remember(route, k); return true }
            }
        }
        return false
    }
    if (held && SlotNav.restsBefore(move.cell, dLine, lanes, keys.size) { isGapKey(keys[it]) }) return true
    val k = keys.getOrNull(move.item)?.takeIf { !isCoveredKey(it) } ?: return true
    nav.item = move.item
    nav.cell = move.cell
    // Where the highlight is going, at once: the next repeat steps on from here even before the tile has the focus,
    // so a held D-pad never stalls on a tile still sliding in.
    FocusMemory.remember(route, k)
    nav.want = move.item
    nav.pending = k
    nav.endedFor = -1
    nav.pendingAt = native.eventTime
    // Laid out: it takes the focus now (landed clears pending). Otherwise the grid glides to it and it takes it then
    // (FollowSlots). Never focus a tile that is only composed ahead (prefetched, not placed), and never a focus
    // hand-back (Nav.focusTick): that asked every item on the screen again and jumped the grid with scrollToItem.
    if (placed(k)) runCatching { nav.requester(k).requestFocus() }
    return true
}

/**
 * A Back handler that goes first while [enabled]: it is added to the dispatcher each time it turns on, so it comes
 * before every handler added earlier, wherever this screen is composed (BackHandler keeps its place from when it
 * was first composed, however late it turns on).
 */
@Composable
internal fun PriorityBack(enabled: Boolean, onBack: () -> Unit) {
    val owner = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current ?: return
    val latest by androidx.compose.runtime.rememberUpdatedState(onBack)
    androidx.compose.runtime.DisposableEffect(enabled, owner) {
        if (!enabled) return@DisposableEffect onDispose { }
        val callback = object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = latest()
        }
        owner.onBackPressedDispatcher.addCallback(callback)
        onDispose { callback.remove() }
    }
}

/** What A does with the tile in hand: puts it down, or, once it has rested on another, makes a folder or fills one. */
internal fun dropWord(): String = Tx.s(
    when (IconGrid.moving?.takeIf { it.armed }?.dwellAct) {
        io.github.zahakj.tandem.data.GridDrop.Action.NEW_FOLDER -> R.string.grid_drag_new_folder
        io.github.zahakj.tandem.data.GridDrop.Action.INTO_FOLDER -> R.string.grid_drag_into_folder
        else -> R.string.grid_hint_drop
    },
)

/** While moving (or carrying) a tile: what the buttons do. */
@Composable
private fun MoveHint(carried: Boolean, widget: Boolean, modifier: Modifier) = KeyHints.Scope(KeyHints.OVERLAY, open = IconGrid.moving != null, withDetails = true) {
    // Where the lower screen says them (KeyHints) nothing is left here, no empty strip either.
    FitHints(modifier.clip(BarShape).background(Palette.Card.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 5.dp)) {
        if (carried) {
            ButtonHint("A", Tx.s(R.string.grid_hint_paste), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.grid_hint_cancel), Palette.Lavender)
        } else {
            // Short words, so it fits the narrow bottom screen too.
            ButtonHint("◀▶", Tx.s(R.string.grid_hint_move), Palette.Sky)
            ButtonHint("A", dropWord(), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.grid_hint_cancel), Palette.Lavender)
            ButtonHint("Y", Tx.s(if (widget) R.string.grid_hint_resize else R.string.grid_hint_carry), Palette.Butter)
            // X marks it and lets more be marked, for moving or tidying several at once (GridSelect.kt).
            ButtonHint("X", Tx.s(R.string.grid_hint_mark), Palette.Lavender)
            PairHint("L1", "R1", Tx.s(R.string.grid_hint_page), Palette.Sky)
        }
    }
}

// --- Dock and corner buttons -----------------------------------------------------------------------------------

/** The dock, its ground and the corner buttons while a folder, a widget's options or a panel that comes down to them ([Sheet.low]) is open over the grid: out of sight, and back as it closes. Only drawn so, they keep their place. */
@Composable
private fun Modifier.underFolder(): Modifier {
    val away = IconGrid.openFolder != null || FolderPopup.route != null || WidgetUi.menuFor != null || Sheet.low > 0
    val a = animateFloatAsState(if (away) 0f else 1f, Motion.fade(if (away) 90 else 220), label = "dock-under-folder")
    return graphicsLayer { alpha = a.value }
}

/**
 * The grid's dock: app icons with the apps drawer first. Styled from the look as the other homes' dock is: a floating
 * pill, a shelf the width of the room between the corner hints, or bare icons; and, with Auto-hide, small and faint
 * until the highlight moves into it. [edge]: the screen's edge it stands in, which takes its length and has its ground.
 */
@Composable
private fun PillDock(dock: List<String>, target: String?, wide: Boolean, modifier: Modifier, edge: EdgeBar.Now? = null) {
    val ctx = LocalContext.current
    val route = Route.Home.key
    val look = Store.settings.look
    val shape = dockIconShape
    PrefetchAppLooks(dock)
    androidx.compose.runtime.SideEffect { IconGrid.dockKeys = listOf("app:*") + dock.map { "app:$it" } }
    val scroll = androidx.compose.foundation.rememberScrollState()
    val shelf = look.dockStyle == "shelf"
    val ground = if (edge == null && look.dockBackground && look.dockStyle != "minimal") 0.86f else 0f
    var inside by remember { mutableStateOf(false) }
    val away = animateFloatAsState(if (look.dockAutoHide && !inside && !Studio.dockLit) 1f else 0f, Motion.move(), label = "grid-dock-away")
    if (edge != null) {
        androidx.compose.runtime.SideEffect { edge.tucked = { away.value } }
        androidx.compose.runtime.DisposableEffect(edge) { onDispose { edge.tray = 0f; edge.tucked = { 0f } } }
    }
    val tucked = remember { { 1f - 0.45f * (if (Store.settings.look.dockAutoHide && !inside && !Studio.dockLit) 1f else 0f) } }
    Row(
        // Clear of the X and Y corner hints either side, whatever the screen's width and the dock's length: a dock too
        // long for the room between them scrolls (the highlighted icon is brought into view), fading at its ends.
        // A background in the pill shape, not a clip: a highlighted icon grows and glows past the pill.
        // Without them it has the whole width, less the same inset.
        modifier.padding(horizontal = if (!gridCorners()) DockInset else if (rowHintsAtFoot() && HomeHints.zoomWithHome && wide) DockCornerClear + ZoomAtFoot else DockCornerClear)
            .onFocusChanged { inside = it.hasFocus }
            // Tucked away: half the size and faint, shrunk towards the screen's edge (read while drawing).
            .graphicsLayer {
                val a = away.value
                val s = 1f - 0.45f * a
                scaleX = s; scaleY = s; alpha = 1f - 0.45f * a
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .then(if (shelf) Modifier.fillMaxWidth() else Modifier)
            .then(if (edge != null) Modifier.onSizeChanged { edge.tray = it.width.toFloat() } else Modifier)
            .studioAnchor("dock")
            .background(Palette.Card.copy(alpha = ground), if (shelf) RoundedCornerShape(20.dp) else RoundedCornerShape(50))
            .padding(vertical = 6.dp)
            // The side padding inside the scroll, so a highlighted end icon grown by Focus size isn't cut at the edge.
            .fadingEdges(scroll, horizontal = true, dpad = false).horizontalScroll(scroll).padding(horizontal = 10.dp)
            // Up goes back to the tile Down left, not to whichever tile sits above this icon (the dock is centred,
            // so focus search slid the highlight over a column or two).
            .onPreviewKeyEvent { e ->
                val back = IconGrid.leftFrom?.takeIf { e.key == Key.DirectionUp } ?: return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) { FocusMemory.remember(route, back); Nav.focusTick++ }
                true
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        DockIcon("app:*", target, route, shape, onFocus = { Panels.focusedApp = null }, onClick = { Panels.openApps() }, tucked = tucked) { AllAppsIcon(it.fillMaxSize()) }
        for (pkg in dock) androidx.compose.runtime.key(pkg) {
            DockIcon("app:$pkg", target, route, shape, onFocus = { Panels.focusedApp = pkg }, onClick = { Dock.open(ctx, pkg) }, onBlur = {
                if (Panels.focusedApp == pkg) Panels.focusedApp = null
            }, tucked = tucked) { AppIcon(pkg, it.fillMaxSize()) }
        }
    }
}

@Composable
private fun DockIcon(
    key: String, target: String?, route: String, shape: androidx.compose.ui.graphics.Shape,
    onFocus: () -> Unit, onClick: () -> Unit, onBlur: () -> Unit = {},
    /** The size the whole dock is drawn at, tucked away. */
    tucked: () -> Float, content: @Composable BoxScope.(Modifier) -> Unit,
) {
    val seen = remember(key) { SizeWatch.Seen(key, "dock") }
    androidx.compose.runtime.SideEffect { seen.meant = tucked }
    androidx.compose.runtime.key(SizeWatch.turn(key)) { FocusCard(
        Modifier.size(42.dp).takesFocus(route, key, key == target).onFocusChanged { seen.lit = it.isFocused; if (!it.isFocused) onBlur() },
        glow = Palette.Sky, shape = shape,
        // No surface of its own at rest: behind a round icon in a rounded place its corners showed dark.
        bare = true,
        // On the icon grid a long press never opens a menu (Y does); a hold here just highlights.
        onLongPress = {},
        // An app (or All apps, "app:*") shows its own details on the other screen.
        onFocus = {
            onFocus(); IconGrid.lastDock = key
            Selection.followNext { IconGrid.spot = null; Selection.current = if (key.startsWith("app:")) Selected.App(key.removePrefix("app:")) else Selected.Home }
        },
        entry = key != "app:*",
        onClick = onClick,
    ) { content(Modifier.sized(seen, inner = true)) } }
}

/** The Side panel command is on R2 alone (its default), so a press of it there is R2 to the Continue card. */
private fun sidePanelOnR2(): Boolean =
    io.github.zahakj.tandem.data.ControllerStore.bindings[Command.SidePanel] == io.github.zahakj.tandem.Binding.of(io.github.zahakj.tandem.Pad.R2)

/** Room the dock keeps from each side for a corner hint: its 18 dp inset, the pill (about 60 dp) and a gap. */
private val DockCornerClear = 88.dp

/** What L1 and R1 take beside a corner hint, and how wide a screen has to be to have them there. */
private val ZoomAtFoot = 108.dp
private val FootRoom = 640.dp

/** The room at each end of a dock with no corner hints beside it. */
private val DockInset = 18.dp

/** X and Y stand beside the dock. With two screens one setting has them ([HomeHints]); one screen can put them away for its dock too. */
private fun gridCorners(): Boolean = !EdgeBar.top(Store.settings.look) && !rowHintsBelow() && (!ScreenRoles.alone || Store.settings.look.cornerButtons)

/** Bottom corners: X swaps the screens (or searches), Y opens the tile menu. Tappable on a touch screen too. */
@Composable
private fun GridCornerHints(wide: Boolean, modifier: Modifier, edge: EdgeBar.Now? = null) {
    if (edge != null) androidx.compose.runtime.DisposableEffect(edge, gridCorners()) { onDispose { edge.left = 0f; edge.right = 0f } }
    if (!gridCorners()) return
    val ctx = LocalContext.current
    val swaps = PageAlong.atHome(ScreenRoles.xSwaps())
    // A tile in hand (or tiles marked): X and Y are the move's, and its pill over the grid says what they do.
    val busy = IconGrid.moving != null || GridSelect.on(null)
    val alpha by animateFloatAsState(if (busy) 0f else 1f, Motion.fade(140), label = "corner-hints")
    // What they stand on goes back into the edge with them: no empty corners.
    if (edge != null) {
        val rests = animateFloatAsState(if (busy || LayoutSwitch.open) 0f else 1f, Motion.move(), label = "corner-rests")
        androidx.compose.runtime.SideEffect { edge.rests = { rests.value } }
    }
    if (busy && alpha == 0f) return
    // Trying layouts X and Y do nothing (the try-on pill says what does).
    val rtl = isRtl
    val inset = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    fun rest(start: Boolean): Modifier = if (edge == null) Modifier else Modifier.onSizeChanged { val w = if (it.width > 0) it.width + inset else 0f; if (start != rtl) edge.left = w else edge.right = w }
    Box(modifier.awayWhileTrying().graphicsLayer { this.alpha = alpha }.padding(horizontal = if (edge != null) 12.dp else 18.dp)) {
        // The screens are stacked, so they trade places up and down; Y opens a menu (equal lines, not Sort's).
        CornerButton("X", if (swaps) Glyph.SwapScreens else Glyph.Search, Modifier.align(Alignment.CenterStart).then(rest(true)),
            Tx.s(if (swaps) R.string.home_spot_hint_swap else R.string.screens_hint_search), ground = edge == null) {
            if (swaps) ScreenRoles.toggle(ctx) else Nav.search = true
        }
        Row(Modifier.align(Alignment.CenterEnd).then(rest(false)), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (wide && rowHintsAtFoot() && HomeHints.zoomWithHome) Box(Modifier.clip(BarShape).background(Palette.Card.copy(alpha = if (edge == null) 0.7f else 0f)).padding(horizontal = 7.dp, vertical = 6.dp)) {
                ZoomGlyphHint(tappable = !busy, color = Palette.Text)
            }
            // Not the menu while Y closes the highlighted game: its own hint says so.
            val closes by remember { androidx.compose.runtime.derivedStateOf { RunningClose.byY((Selection.current as? Selected.GameItem)?.game) != null } }
            if (!closes) CornerButton("Y", Glyph.Menu, Modifier, Tx.s(R.string.home_spot_hint_options), ground = edge == null) {
                FocusMemory.get(Route.Home.key)?.let { k -> if (!k.startsWith("app:")) IconGrid.openMenu(k, null) }
            }
        }
    }
}

@Composable
private fun CornerButton(button: String, glyph: Glyph, modifier: Modifier, label: String, ground: Boolean = true, onTap: () -> Unit) {
    Row(
        // A screen reader says what it does: the glyph alone says nothing to it.
        modifier.testTag("bare-hint").clip(BarShape).background(Palette.Card.copy(alpha = if (ground) 0.7f else 0f)).swallowTaps(onTap)
            .semantics(mergeDescendants = true) { contentDescription = "$button: $label"; role = androidx.compose.ui.semantics.Role.Button }
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ButtonHint(button, "", Palette.Muted)
        GlyphIcon(glyph, Palette.Text, Modifier.size(20.dp))
    }
}

// --- Tile menu ---------------------------------------------------------------------------------------------------

/**
 * Y on a tile: the tile lifts out over the blurred grid with its actions beside it. Composed in the
 * app root (outside the blurred screen) by [IconGridMenuHost].
 */
@Composable
private fun TileMenuPanel(catalog: GridCatalog, arranged: List<String>) {
    val ctx = LocalContext.current
    val open = IconGrid.menu != null
    val about = rememberLatest(IconGrid.menu)
    PanelGuard(open)
    // Y again puts the tile back, as B does (on a group's level, it closes the whole card).
    InterceptButtons(open) { b ->
        when (b) {
            Button.Y -> IconGrid.closeMenu()
            // The press that opened the card stays down: the tile it lifted is picked up from there.
            Button.Grab -> IconGrid.menu?.let { t ->
                IconGrid.closeMenu()
                pickUp(t.key, t.folder, if (t.folder == null) homeShown().slots else IconGrid.folderShown?.takeIf { IconGrid.openFolder == t.folder }?.slots ?: IconGridStore.folder(t.folder)?.items.orEmpty())
            }
            else -> Unit
        }
        true
    }
    ActionMenuHost(open, onClose = { IconGrid.closeMenu() }) spec@{
        val t = about ?: return@spec null
        // Tiles marked on this grid: what to do with them (GridSelect.kt), on a tile or an empty spot alike.
        if (GridSelect.on(t.folder)) return@spec selectionMenuSpec(t, catalog, ctx)
        // An empty spot: the lift with Pip and the groups of what can be done here (GridSpots.kt).
        if (isGapKey(t.key)) return@spec gapMenuSpec(t, catalog, ctx)
        val item = catalog.item(t.key) ?: return@spec null
        liftSpec(t, item, ctx)
    }
    GrabChargeRing()
}

/**
 * Y on a tile: it lifts where it is with a short card beside it. Open and Edit, Close game while the game runs, and on a
 * game its own list (gameActions). Systems, lists and folders skip the card (IconGrid.openMenu). Everything else is in Edit
 * (TileEditor.kt); holding Y picks the tile up to move it.
 */
private fun liftRoute(t: TileMenuTarget) = IconGrid.MENU_ROUTE + ":lift:" + (t.folder ?: "") + ":" + t.key

/** Whether the system has games and not one of them a cover. */
internal fun artless(platformId: String): Boolean {
    val lib = io.github.zahakj.tandem.Libraries.all.orEmpty().firstOrNull { it.platform.id == platformId } ?: return false
    return lib.games.isNotEmpty() && lib.games.none { lib.box(it) != null }
}

@Composable
internal fun liftSpec(t: TileMenuTarget, item: GridItem, ctx: Context): MenuSpec {
    val widget = item.kind == TileKind.Widget
    val actions = buildList {
        val pkg = item.pkg?.takeIf { item.kind == TileKind.App }
        when {
            // A widget has nothing to open: its own options take Open's place.
            widget -> item.widgetId?.let { id -> add(MenuAction("options", Tx.s(R.string.widgets_menu_options), Glyph.Pencil, item.color) {
                IconGrid.closeMenu(); WidgetUi.openMenu(id, WidgetArea.Top, inEditor = false)
            }) }
            pkg != null -> appMenuActions(ctx, pkg, done = { IconGrid.closeMenu() }, close = { IconGrid.closeMenu() }).firstOrNull { it.id == "open" }?.let { add(it) }
            else -> add(openAction(t, item))
        }
        // A game still open can be closed from here too, as from its game menu: right under Resume.
        runningOf(item.game?.takeIf { item.kind == TileKind.Game || item.kind == TileKind.Now })?.let { r -> add(closeGameAction(ctx, r) { IconGrid.closeMenu() }) }
        val g = item.game?.takeIf { item.kind == TileKind.Game }
        // A game's own list, as Y gives it everywhere (Overlays.kt).
        if (g != null) addAll(gameActions(
            g, close = { IconGrid.closeMenu() },
            back = { IconGrid.openMenu(t.key, t.folder); FocusMemory.remember(liftRoute(t) + ":main", "myrating") },
            edit = { IconGrid.closeMenu(); TileEditor.open(t.key, t.folder) }, around = null,
        ))
        else if (item.kind != TileKind.Now) add(MenuAction("edit", Tx.s(R.string.grid_lift_edit), Glyph.Pencil, Palette.Lavender) {
            IconGrid.closeMenu()
            TileEditor.open(t.key, t.folder)
        })
        // The hero has nothing to edit as a tile: its look is the Studio's.
        else add(MenuAction("studio", Tx.s(R.string.studio_customize_this), Glyph.Sparkle, Palette.Accent) { IconGrid.closeMenu(); Studio.show(spot = "hero") })
        // Where one of Tandem's own apps stands, right under Open.
        item.builtIn?.let { add(1, OwnApps.placeAction(ctx, it.id)) }
    }
    // Holding Y picks a tile up on the home grid and in a folder kept by hand and shown as a grid, nowhere else (gridCanGrab).
    val movable = item.kind != TileKind.Now && Store.settings.look.homeLayout == "grid" &&
        t.folder?.let { IconGridStore.folder(it) }?.let { it.sort == FolderSort.MANUAL && it.shownView() == FolderViews.GRID } != false
    return MenuSpec(
        liftRoute(t), NewWrap.name(item.game, item.title),
        listOf(item.type, item.detail).filter { it.isNotEmpty() }.joinParts(), item.color, actions,
        aspect = if (widget) GridWidgets.span(t.key).let { it.w.toFloat() / it.h } else 1f,
        // In a folder shown as a list the row itself is lifted, as in a system's list: a tile's picture doesn't fill a row.
        compact = t.folder?.let { IconGridStore.folder(it) }?.shownView() != FolderViews.LIST,
        pip = PipPeek.Small, footer = if (movable) Tx.s(R.string.grid_lift_hold_move) else null,
    ) {
        if (widget) item.widgetId?.let { Widgets.byId(it) }?.let { w ->
            WidgetView(w, GridWidgets.sizeFor(GridWidgets.span(t.key)), Modifier.fillMaxSize(), WidgetArea.Top, interactive = false, grid = true)
        } else LiftedTileArt(item)
    }
}

/** Open (or Play, or Resume) for a tile. */
private fun openAction(t: TileMenuTarget, item: GridItem): MenuAction = MenuAction(
    "open",
    Tx.s(when { item.kind != TileKind.Game -> R.string.grid_menu_open; RunningGames.list.any { it.game?.key == item.game?.key } -> R.string.grid_menu_resume; else -> R.string.grid_menu_play }),
    Glyph.Play, Palette.Mint,
) { IconGrid.closeMenu(); IconGrid.openedFrom = t.key.takeIf { t.folder == null }; item.open() }

/**
 * A ring that runs round the highlighted tile while Y is held, filling as the hold charges, so a pick-up never comes
 * as a surprise and a quick tap is plainly a tap. Drawn over everything, in window coordinates, where the tile is.
 */
@Composable
private fun GrabChargeRing() {
    val span = io.github.zahakj.tandem.GrabCharge.span ?: return
    val coords = ActionMenu.origin?.takeIf { it.isAttached } ?: return
    // Round the lifted tile while its card is open.
    val lifted = ActionMenu.lifted?.takeIf { IconGrid.menu != null }
    val bounds = lifted ?: remember(span) { coords.boundsInRoot() }
    var self by remember { mutableStateOf(Offset.Zero) }
    val progress = remember(span) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(span) {
        val total = (span.last - span.first).coerceAtLeast(1L)
        val left = (span.last - android.os.SystemClock.uptimeMillis()).coerceIn(0L, total)
        progress.snapTo(1f - left / total.toFloat())
        progress.animateTo(1f, tween(left.toInt(), easing = androidx.compose.animation.core.LinearEasing))
    }
    val density = LocalDensity.current
    val round = ActionMenu.originRound
    val ring = Palette.highlightFor(Palette.Butter)
    Box(Modifier.fillMaxSize().onGloballyPositioned { self = it.positionInRoot() }) {
        val pad = with(density) { 7.dp.toPx() }
        Canvas(
            Modifier.absoluteOffset { androidx.compose.ui.unit.IntOffset((bounds.left - self.x - pad).toInt(), (bounds.top - self.y - pad).toInt()) }
                .size(with(density) { (bounds.width + pad * 2).toDp() }, with(density) { (bounds.height + pad * 2).toDp() }),
        ) {
            // Nothing for the first quarter (about 100 ms), so a quick tap never flashes a ring; then it sweeps round.
            val p = ((progress.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (p <= 0f) return@Canvas
            val stroke = 3.dp.toPx()
            val r = CornerRadius(bounds.width * round + pad)
            val outline = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(stroke / 2, stroke / 2, size.width - stroke / 2, size.height - stroke / 2, r))
            }
            val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(outline, false) }
            val part = androidx.compose.ui.graphics.Path()
            measure.getSegment(0f, measure.length * p, part, true)
            drawPath(outline, ring.copy(alpha = 0.18f * p), style = Stroke(stroke))
            drawPath(part, ring, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/**
 * Everything that can be done to a tile, for the edit screen (TileEditor.kt), which sorts them into sections, with the
 * pages for folders, sorting and deleting. Moving (hold Y) and marking (X while moving) aren't here.
 */
internal fun tileMenuSpec(t: TileMenuTarget, item: GridItem, catalog: GridCatalog, ctx: Context): MenuSpec? {
    // A widget: its options, size, its own actions and Remove (GridWidgets.kt).
    if (item.kind == TileKind.Widget) return widgetMenuSpec(item, homeShown().slots, ctx)
    val routeKey = IconGrid.MENU_ROUTE + ":" + t.key
    val inFolder = t.folder
    val c = IconGridStore.config
    val holder = inFolder?.let { IconGridStore.folder(it) }
    val sorted = holder != null && holder.sort != FolderSort.MANUAL
    val isFolder = item.kind == TileKind.Folder
    // The slots the tile sits in as they show (with gaps), for Move.
    val siblings = if (inFolder == null) homeShown().slots
    else IconGrid.folderShown?.takeIf { IconGrid.openFolder == inFolder }?.slots ?: holder?.items.orEmpty()
    val route = if (inFolder == null) Route.Home.key else IconGrid.folderRoute(inFolder)
    // A new folder made from here goes in this folder when it can hold one, else on the home grid; a folder tile only
    // fits in it when that isn't too deep.
    val newDepth = (if (inFolder != null && GridTree.canHoldFolder(c, inFolder)) GridTree.depthOf(c, inFolder) else 0) + 1
    val canMake = !isFolder || newDepth + 1 + GridTree.heightOf(c, item.folderId.orEmpty()) <= GridTree.MAX_DEPTH
    val actions = buildList {
        // An app gets the same menu as in the dock and the drawer (AppActionMenu.kt); it's already on the grid.
        val pkg = item.pkg?.takeIf { item.kind == TileKind.App }
        if (pkg != null) addAll(appMenuActions(ctx, pkg, done = { IconGrid.closeMenu() }, close = { IconGrid.closeMenu() }).filter { it.id != "home" })
        else             add(openAction(t, item))
        // A game still open can be closed from here too, as from its game menu.
        runningOf(item.game?.takeIf { item.kind == TileKind.Game || item.kind == TileKind.Now })?.let { r -> add(closeGameAction(ctx, r) { IconGrid.closeMenu() }) }
        item.game?.takeIf { item.kind == TileKind.Game }?.let { g -> add(StatusUi.action(g) { IconGrid.menuPage("status"); StatusUi.focusPage(IconGrid.MENU_ROUTE + ":" + t.key, g) }) }
        item.game?.takeIf { item.kind == TileKind.Game }?.let { g -> add(RatingUi.action(g) { IconGrid.closeMenu() }) }
        item.game?.takeIf { item.kind == TileKind.Game && SaveUi.offered }?.let { g -> add(SaveUi.action(g) { IconGrid.closeMenu() }) }
        if (item.kind != TileKind.Now) {
            // Folders hold shortcuts: a tile can go into another folder and stay here too. A folder has one place.
            if (canMake || folderChoices(listOf(t.key), inFolder, move = true) {}.isNotEmpty()) {
                add(MenuAction("folder", Tx.s(R.string.grid_sel_move_to_folder), Glyph.Folder, Palette.Butter) { IconGrid.menuPage("move") })
            }
            if (!isFolder) add(MenuAction("also", Tx.s(R.string.grid_sel_also_add), Glyph.Plus, Palette.Butter, sub = Tx.s(R.string.grid_menu_also_add_sub)) { IconGrid.menuPage("add") })
        }
        if (inFolder != null) {
            val up = IconGridStore.parentOf(inFolder)
            add(MenuAction("out", if (up != null) Tx.s(R.string.grid_menu_move_up, up.name) else Tx.s(R.string.grid_menu_take_out), Glyph.Back, Palette.Butter) {
                keepPlaces(inFolder)
                GridUndoUi.run(holder?.name?.let { Tx.s(R.string.grid_menu_took_out, item.title, it) } ?: Tx.s(R.string.grid_menu_took_out_folder, item.title)) {
                    IconGridStore.takeOut(t.key, inFolder, homeShown(), item.default)
                }
                IconGrid.closeMenu()
            })
        }
        // A system none of whose games has a cover yet: getting the art is the thing to do, so it is on the edit screen's first page.
        item.platformId?.takeIf { item.kind == TileKind.System && artless(it) }?.let { id ->
            add(MenuAction("scrape", Tx.s(R.string.menus_group_scrape), Glyph.Download, Palette.Butter) {
                IconGrid.menu = null
                ScrapeUi.open(io.github.zahakj.tandem.data.ScrapeScope.System(id))
            })
        }
        // A game's own options are its edit screen's (GameEdit.kt), which a game tile's Edit opens.
        if (item.game == null && (item.platformId != null || item.collectionId != null || item.kind == TileKind.Genres || item.kind == TileKind.Genre)) {
            add(MenuAction("options", Tx.s(R.string.grid_menu_sort_view), Glyph.Sort, Palette.Sky) {
                IconGrid.menu = null
                when {
                    item.platformId != null -> Nav.openGroupMenu(GroupTarget.System(item.platformId))
                    item.kind == TileKind.Genres -> Nav.openGroupMenu(GroupTarget.Genres)
                    item.kind == TileKind.Genre -> Nav.openGroupMenu(GroupTarget.Collection(item.key))
                    item.collectionId != null -> Nav.openGroupMenu(GroupTarget.Collection(item.collectionId))
                }
            })
        }
        // On the home grid a console (or a collection, folder or game) comes in sizes: bigger, it wears its wide art.
        if (inFolder == null && item.kind != TileKind.Now && io.github.zahakj.tandem.data.GridSizes.sizable(t.key)) {
            val span = GridWidgets.span(t.key)
            add(MenuAction(
                "resize", Tx.s(R.string.grid_menu_size), Glyph.Corners, Palette.Butter, value = span.label, sub = Tx.s(R.string.grid_menu_size_sub),
                choices = io.github.zahakj.tandem.data.GridSizes.TILE.map { s -> MenuChoice(s.label, s == span) { GridWidgets.resize(t.key, s) } },
            ) { GridWidgets.resize(t.key) })
        }
        // A widget next to it, any kind in any size (issue #68): the add panel’s widgets, looking for room just after this tile.
        if (inFolder == null) add(MenuAction("addwidget", Tx.s(R.string.grid_menu_add_widget), Glyph.Layers, Palette.Mint, sub = Tx.s(R.string.grid_spot_widget_sub)) {
            val from = homeShown().slots.indexOf(t.key).let { if (it < 0) 0 else it + 1 }
            IconGrid.closeMenu()
            FocusMemory.forget(IconGrid.ADD_ROUTE + ":widgets")
            IconGrid.addAt = null; IconGrid.addFrom = from; IconGrid.addFilter = WIDGETS; IconGrid.adding = true
        })
        if (FolderLooks.designable(item)) add(MenuAction("design", Tx.s(R.string.grid_menu_design), Glyph.Theme, Palette.Lavender) {
            IconGrid.closeMenu(); FolderDesign.open(t.key)
        })
        val fid = item.folderId?.takeIf { isFolder }
        if (fid != null) {
            add(MenuAction("rename", Tx.s(R.string.grid_menu_rename), Glyph.Pencil, Palette.Butter) {
                IconGrid.closeMenu()
                TextEntry.ask({ Tx.s(R.string.grid_menu_rename_title) }, item.title) { name -> name.trim().takeIf { it.isNotEmpty() }?.let { IconGridStore.renameFolder(fid, it) } }
            })
            val own = IconGridStore.folder(fid)?.sort ?: FolderSort.MANUAL
            // A smart folder keeps the order its rule sets.
            if (IconGridStore.folder(fid)?.smart != true) add(MenuAction("sortin", Tx.s(R.string.grid_menu_sort_inside), Glyph.Sort, Palette.Sky, value = FolderSort.label(own)) { IconGrid.menuPage("sort:$fid") })
            add(MenuAction("viewin", Tx.s(R.string.grid_menu_view_as), Glyph.Grid, Palette.Sky, value = FolderViews.label(IconGridStore.folder(fid)?.shownView() ?: FolderViews.GRID),
                help = Tx.s(R.string.grid_menu_view_as_help)) { IconGrid.menuPage("view:$fid") })
            add(MenuAction("delete", Tx.s(R.string.grid_menu_delete), Glyph.Trash, Palette.Peach, more = true) {
                val f = IconGridStore.folder(fid)
                if (f != null && f.items.none { it.isNotEmpty() }) {
                    GridUndoUi.run(Tx.s(R.string.grid_menu_deleted, f.name)) { IconGridStore.deleteFolder(fid, homeShown(), keep = true) }
                    IconGrid.closeMenu()
                } else IconGrid.menuPage("delete:$fid")
            })
            // Hiding is undoable (the toast offers it); unhiding is the plain Unhide.
            if (item.hidden) add(hideAction(Tx.s(R.string.grid_menu_unhide_folder), true, undo = { HiddenFolders.setGridFolderHidden(fid, true) }) {
                IconGrid.closeMenu()
                keepPlaces(inFolder)
                HiddenFolders.setGridFolderHidden(fid, false)
            }) else add(MenuAction("hidefolder", Tx.s(R.string.grid_menu_hide_folder), Glyph.Eye, Palette.Lavender, more = true) {
                IconGrid.closeMenu()
                keepPlaces(inFolder)
                GridUndoUi.run(Tx.s(R.string.grid_sel_hid, item.title)) { HiddenFolders.setGridFolderHidden(fid, true) }
            })
        }
        val system = item.platformId?.takeIf { item.kind == TileKind.System }
        if (system != null) {
            // Arranged like a folder: empty spots, folders and widgets inside, and every game still there (SystemFolders).
            if (IconGridStore.systemFolder(system) == null) add(MenuAction("arrange", Tx.s(R.string.grid_menu_arrange), Glyph.Grid, Palette.Mint, sub = Tx.s(R.string.grid_menu_arrange_sub)) {
                IconGrid.closeMenu(); SystemFolders.arrange(system)
            }) else add(MenuAction("unarrange", Tx.s(R.string.grid_spot_unarrange), Glyph.Sort, Palette.Sky, more = true) {
                IconGrid.closeMenu(); SystemFolders.unarrange(system)
            })
            val listed = HiddenFolders.listed(system, null)
            if (listed) add(hideAction(Tx.s(R.string.grid_menu_unhide_system), true, undo = { HiddenFolders.hide(system, null) }) {
                IconGrid.closeMenu()
                keepPlaces(inFolder)
                HiddenFolders.unhide(system, null)
            }) else add(MenuAction("hidefolder", Tx.s(R.string.grid_menu_hide_system), Glyph.Eye, Palette.Lavender, more = true) {
                IconGrid.closeMenu()
                keepPlaces(inFolder)
                GridUndoUi.run(Tx.s(R.string.grid_sel_hid, item.title), systems = listOf(system)) { HiddenFolders.hide(system, null) }
                Nav.focusTick++
            })
        }
        if (item.kind != TileKind.Now && !isFolder) add(MenuAction("remove", Tx.s(if (inFolder == null) R.string.grid_sel_remove_home else R.string.grid_sel_remove_folder), Glyph.Close, Palette.Peach, more = true) {
            keepPlaces(inFolder)
            GridUndoUi.run(Tx.s(R.string.grid_sel_removed, NewWrap.name(item.game, item.title))) {
                if (inFolder == null) IconGridStore.removeFromHome(t.key) else IconGridStore.removeFromFolder(t.key, inFolder)
            }
            IconGrid.closeMenu()
        })
        // The grid as a whole (Add to home, Tidy up, Undo, Search, Swap screens) lives on an empty spot's Y now
        // (GridSpots.kt); sorting the folder this tile is in stays with the tile.
        if (inFolder != null) add(MenuAction("sortfolder", Tx.s(R.string.grid_menu_sort_folder), Glyph.Sort, Palette.Sky, value = FolderSort.label(holder?.sort ?: FolderSort.MANUAL), more = true) {
            IconGrid.menuPage("sort:$inFolder")
        })
    }
    val p = IconGrid.folderPage.takeIf { IconGrid.choosingFolder }
    val back = { IconGrid.choosingFolder = false; IconGrid.folderPage = null }
    val page = when {
        p == null -> null
        p == "status" -> item.game?.let { g -> StatusUi.page(g, onBack = back) { IconGrid.closeMenu() } }
        p == "move" || p == "add" -> {
            val move = p == "move"
            val pick: (io.github.zahakj.tandem.data.HomeFolder) -> Unit = { f ->
                keepPlaces(inFolder)
                suggestForFirst(ctx, f.id, item)
                GridUndoUi.run(Tx.s(if (move) R.string.grid_drag_moved_into else R.string.grid_sel_added_to, item.title, f.name)) {
                    if (move) IconGridStore.moveIntoFolder(t.key, inFolder, f.id) else IconGridStore.addToFolder(t.key, f.id)
                }
                IconGrid.closeMenu()
            }
            val rows = folderChoices(listOf(t.key), inFolder, move, pick)
            MenuPage(
                Tx.s(if (move) R.string.grid_sel_move_to_folder_title else R.string.grid_sel_also_add_title),
                rows + listOfNotNull(MenuAction("new", Tx.s(R.string.grid_spot_new_folder), Glyph.Plus, Palette.Mint) {
                    IconGrid.closeMenu()
                    TextEntry.ask({ Tx.s(R.string.grid_folder_name_title) }, Tx.s(R.string.grid_folder_default)) { name ->
                        val n = name.trim().ifEmpty { Tx.s(R.string.grid_folder_unnamed) }
                        keepPlaces(inFolder)
                        var made = ""
                        GridUndoUi.run(Tx.s(R.string.grid_drag_made_folder, n)) {
                            made = IconGridStore.createFolder(n, listOf(t.key), inFolder, homeShown(), IconGridStore.config.folders.size, move = move, fromShown = shownFor(inFolder))
                        }
                        FolderDesign.suggest(ctx, made, item)
                        FocusMemory.remember(routeFor(IconGridStore.parentOf(made)?.id), "folder:$made")
                        Nav.focusTick++
                    }
                }.takeIf { canMake }),
                onBack = back,
            )
        }
        p.startsWith("sort:") -> {
            val id = p.removePrefix("sort:")
            val now = IconGridStore.folder(id)?.sort ?: FolderSort.MANUAL
            MenuPage(
                IconGridStore.folder(id)?.name?.let { Tx.s(R.string.grid_sort_page, it) } ?: Tx.s(R.string.grid_sort_page_folder),
                FolderSort.ALL.map { (s, label) ->
                    MenuAction("s:$s", label, Glyph.Sort, Palette.Sky, value = if (s == now) "✓" else null, sub = if (s == FolderSort.MANUAL) Tx.s(R.string.grid_sort_manual_sub) else null) {
                        IconGridStore.setFolderSort(id, s)
                        Sounds.toggle(true)
                        Toasts.show(if (s == FolderSort.MANUAL) Tx.s(R.string.grid_sort_manual_done) else Tx.s(R.string.grid_sort_done, label))
                        IconGrid.closeMenu()
                    }
                },
                onBack = back,
            )
        }
        p.startsWith("view:") -> {
            val id = p.removePrefix("view:")
            val now = IconGridStore.folder(id)?.view
            val blurbs = mapOf(
                FolderViews.GRID to R.string.grid_view_grid_sub, FolderViews.LIST to R.string.grid_view_list_sub, FolderViews.SHELF to R.string.grid_view_shelf_sub,
                FolderViews.CASE to R.string.grid_view_case_sub, FolderViews.CAROUSEL to R.string.grid_view_carousel_sub,
            )
            MenuPage(
                IconGridStore.folder(id)?.name?.let { Tx.s(R.string.grid_view_page, it) } ?: Tx.s(R.string.grid_view_page_folder),
                // First, no view of its own: the folder goes by the setting, and says which view that is now.
                listOf(MenuAction("v:auto", Tx.s(R.string.grid_view_auto), Glyph.Views, Palette.Butter, value = if (now == null) "✓" else null, sub = FolderViews.label(FolderViews.shown(null, Store.settings.look.openView))) {
                    IconGridStore.setFolderView(id, null)
                    Sounds.toggle(true)
                    IconGrid.closeMenu()
                }) + FolderViews.ALL.map { (v, label) ->
                    MenuAction("v:$v", label, Glyph.Grid, Palette.Sky, value = if (v == now) "✓" else null, sub = blurbs[v]?.let { Tx.s(it) }) {
                        IconGridStore.setFolderView(id, v)
                        Sounds.toggle(true)
                        IconGrid.closeMenu()
                    }
                },
                onBack = back,
            )
        }
        p.startsWith("delete:") -> {
            val id = p.removePrefix("delete:")
            val f = IconGridStore.folder(id)
            val up = IconGridStore.parentOf(id)?.name
            val subs = GridTree.descendants(c, id).size
            val deleted = f?.name?.let { Tx.s(R.string.grid_menu_deleted, it) } ?: Tx.s(R.string.grid_menu_deleted_folder)
            MenuPage(
                f?.name?.let { Tx.s(R.string.grid_delete_page, it) } ?: Tx.s(R.string.grid_delete_page_folder),
                listOf(
                    MenuAction("keep", Tx.s(R.string.grid_delete_keep), Glyph.Folder, Palette.Mint, sub = up?.let { Tx.s(R.string.grid_delete_keep_sub, it) } ?: Tx.s(R.string.grid_delete_keep_sub_home)) {
                        GridUndoUi.run(deleted) { IconGridStore.deleteFolder(id, homeShown(), keep = true, defaults = catalog.defaults.toSet()) }
                        // Focus lands on the first thing that took the folder's place.
                        f?.items?.firstOrNull { it.isNotEmpty() }?.let { FocusMemory.remember(route, it) }
                        IconGrid.closeMenu()
                    },
                    MenuAction(
                        "all", Tx.s(if (subs > 0) R.string.grid_delete_all_subfolders else R.string.grid_delete_all_shortcuts), Glyph.Trash, Palette.Peach,
                        sub = Tx.s(R.string.grid_delete_all_sub), hold = true,
                    ) {
                        GridUndoUi.run(deleted) { IconGridStore.deleteFolder(id, homeShown(), keep = false) }
                        IconGrid.closeMenu()
                    },
                ),
                onBack = back,
            )
        }
        else -> null
    }
    return MenuSpec(
        routeKey, NewWrap.name(item.game, item.title), listOf(item.type, item.detail).filter { it.isNotEmpty() }.joinParts(), item.color, actions, page,
    ) { LiftedTileArt(item) }
}


/**
 * A tile lifted into its Y menu: drawn exactly as on the grid (the same art at the same size, in the same shape and
 * corner, so a designed folder's letter or icon keeps its proportions) and scaled as a whole to the room it has.
 */
@Composable
internal fun LiftedTileArt(item: GridItem) {
    val tile = IconGrid.liftTile
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val s = if (tile > 0.dp) maxWidth / tile else 1f
        TileFace(item, tile, tile, tile, FolderLooks.cornerOf(item.style, tile, IconGrid.liftCorner), Modifier.requiredSize(tile).graphicsLayer { scaleX = s; scaleY = s })
    }
}

/** The view this folder shows: its own, or the one the games view setting says. */
internal fun io.github.zahakj.tandem.data.HomeFolder.shownView(): String = FolderViews.shown(view, Store.settings.look.openView)

/**
 * The open folder, whose popup is [own], is what the buttons act on: nothing is open over it (a popup of any kind, the
 * keyboard, a question, a game starting). The folder's own guard is the one panel not counted.
 */
internal fun folderHasButtons(own: Any?): Boolean = Layers.top === own && !Nav.hasOverlay(ignoredPanels = 1)

/** The icon grid's Y menu, composed in the app root so it sits above the blurred screen. */
@Composable
fun IconGridMenuHost() {
    val data = IconGrid.menuData ?: return
    TileMenuPanel(data.first, data.second)
}

// --- Folders of tiles ------------------------------------------------------------------------------------------

/**
 * A folder the user made: its tiles in a big rounded panel over the grid. A folder inside opens in the same panel,
 * with the way back in the header (Home › Games › RPGs); B goes up one level.
 */
@Composable
private fun HomeFolderPanel(catalog: GridCatalog) {
    val ctx = LocalContext.current
    // Make it yours shows Games view in a folder: this panel, with nothing opened (StudioPlace). It guards nothing and
    // takes no buttons then; they stay the Studio's.
    val opened = IconGrid.openFolder
    val id = opened ?: StudioPlace.folder()
    val standIn = opened == null && id != null
    val shown = rememberLatest(id)
    val visible = id != null
    PanelGuard(opened != null)
    // B while moving a tile in here puts it back; with tiles marked, the marks go; otherwise up a level (or closed).
    // While carrying a tile, B goes up like any other time.
    val close: () -> Unit = {
        val open = IconGrid.openFolder
        when {
            open == null -> if (Studio.open) Studio.tapB()
            IconGrid.moving?.let { it.folder != null && !it.carried } == true -> cancelMove()
            open != null && GridSelect.on(open) -> GridSelect.clear()
            else -> {
                val up = open?.let { IconGridStore.parentOf(it) }
                if (up != null && open != null) {
                    FocusMemory.remember(IconGrid.folderRoute(up.id), "folder:$open")
                    IconGrid.openFolder = up.id
                    Sounds.back()
                } else IconGrid.openFolder = null
                Nav.focusTick++
            }
        }
    }
    // The panel grows out of the folder's tile and shrinks back into it (PanelMorph.kt).
    val morph = rememberMorph(visible) {
        val key = "folder:$id"
        catalog.item(key)?.let { tileMorph(key.takeIf { IconGrid.openedFrom == it }, it.art, it.color) }
    }
    val full = FolderOpen.fullscreen
    OverlayPanel(visible, onClose = close, morph = morph, blursBehindMenus = true, fullscreen = full, withDetails = true) {
        val fid = shown ?: return@OverlayPanel
        // Gone, or hidden away while open (its own menu, or the private-mode combo): close it.
        val folder = IconGridStore.folder(fid)?.takeIf { Privacy.canShowHomeFolder(it) }
        if (folder == null) {
            if (IconGrid.openFolder != null) LaunchedEffect(Unit) { IconGrid.openFolder = null; Nav.focusTick++ }
            return@OverlayPanel
        }
        val moving = IconGrid.moving?.takeIf { it.folder == fid }
        val route = IconGrid.folderRoute(fid)
        val sorted = folder.sort != io.github.zahakj.tandem.data.FolderSort.MANUAL
        // The slots' keys (empty spots included), filled in below once the panel knows its columns.
        val view = remember(fid) { arrayOf(emptyList<String>()) }
        // In the Shelf and Case views, the folder each shown thing really sits in (a genre shelf's games are in that genre's folder).
        val owners = remember(fid) { HashMap<String, String>() }
        val tiles = rememberMade(folder, catalog) { SystemFolders.contents(folder, catalog).size }
        val selecting = IconGrid.selecting?.takeIf { it.folder == fid } != null
        val shownView = folder.shownView()
        // Under another popup the folder takes no buttons: they are that popup's, or nobody's.
        val own = LocalLayer.current
        InterceptButtons(visible && !standIn) { b ->
            if (!folderHasButtons(own)) return@InterceptButtons false
            val mv = IconGrid.moving
            if (mv != null && !mv.carried) {
                if (mv.folder == fid) when (b) {
                    Button.Y -> carryMove()
                    Button.X, Button.Select -> GridSelect.fromMove()
                    Button.L1, Button.R1 -> moveTilePage(if (b == Button.R1) 1 else -1, 3)
                    else -> Unit
                }
                return@InterceptButtons true
            }
            val at = FocusMemory.get(route)?.takeIf { it in view[0] }
            when {
                // A tile's menu, or Add here on an empty spot (the only thing Y does while a tile is carried); with
                // tiles marked, what to do with them.
                // Y held on a tile: picked up to move, as on the home grid.
                b == Button.Grab && mv == null && at != null && owners[at] == null && grabbable(at) && !sorted && !selecting ->
                    pickUp(at, fid, IconGrid.folderShown?.takeIf { IconGrid.openFolder == fid }?.slots ?: folder.items)
                (b == Button.Y || b == Button.Grab) && IconGrid.menu == null -> at?.takeIf { mv == null || isGapKey(it) }?.let { IconGrid.openMenu(it, owners[it] ?: fid) }
                // Read more, Favourite and the captures: the same here as on any screen.
                itemCommand(b) -> Unit
                // Start opens over a folder as over the home (and over a system's or a genre's games).
                b == Button.Start && mv == null -> StartMenu.show()
                // X or Select marks (or unmarks) the highlighted tile while marking.
                (b == Button.X || b == Button.Select) && GridSelect.on(fid) -> at?.let { GridSelect.toggle(fid, it) }
                // X: the next way of showing it (grid, shelf, case).
                b == Button.X && mv == null -> {
                    val next = FolderViews.next(shownView)
                    IconGridStore.setFolderView(fid, next)
                    Sounds.page()
                    Toasts.show(Tx.s(R.string.grid_view_switched, FolderViews.label(next)))
                }
                // L1 / R1: bigger or smaller tiles in a grid, as on the home grid; a long jump in the other views (ShoulderJump.kt).
                b == Button.L1 || b == Button.R1 -> {
                    val by = if (b == Button.R1) 1 else -1
                    if (!ShoulderJump.run(ctx, shownView, by)) IconGrid.zoomTap(by)
                }
            }
            true
        }
        // The way here from the home grid, for the header.
        val config = IconGridStore.config
        val trail = remember(config, fid, io.github.zahakj.tandem.Lang.revision.intValue) {
            listOf(Tx.s(R.string.grid_trail_home)) + io.github.zahakj.tandem.data.GridTree.trail(config, fid).dropLast(1).map { it.name }
        }
        val subtitle = if (sorted) Tx.p(R.plurals.grid_items_sorted, tiles, tiles, io.github.zahakj.tandem.data.FolderSort.label(folder.sort)) else Tx.p(R.plurals.grid_items, tiles)
        FolderSheet(folder.name, subtitle, folderColor(folder.color), onBack = close, art = catalog.item("folder:$fid")?.art, trail = trail, fullscreen = full, clips = !rememberInHand(moving != null && !moving.carried), actions = {
            // Marking tiles keeps its pill (it is a button) in the header.
            if (selecting) SelectPill(fid, compact = true)
        }, foot = if (selecting) { { SelectHints() } } else null) {
            // The hints themselves go to the details screen, like every hint (HintsBelow).
            if (!selecting) HintsBelow.Show(ownsA = ScreenRoles.alone && IconGrid.moving != null) {
                when {
                    moving != null && !moving.carried -> {
                        ButtonHint("A", dropWord(), Palette.Mint); Spacer(Modifier.width(10.dp))
                        ButtonHint("B", Tx.s(R.string.grid_hint_cancel), Palette.Lavender); Spacer(Modifier.width(10.dp))
                        ButtonHint("Y", Tx.s(R.string.grid_hint_carry), Palette.Butter); Spacer(Modifier.width(10.dp))
                        ButtonHint("X", Tx.s(R.string.grid_hint_mark), Palette.Lavender); Spacer(Modifier.width(10.dp))
                        PairHint("L1", "R1", Tx.s(R.string.grid_hint_page), Palette.Sky)
                    }
                    IconGrid.moving?.carried == true -> ButtonHint("A", Tx.s(R.string.grid_hint_paste), Palette.Mint)
                    else -> {
                        // X names the view it goes to (its meaning changes), so it keeps its words; zoom and the menu are
                        // pictures like everywhere else (Button hints: icons).
                        ButtonHint("Y", Tx.s(R.string.grid_hint_options), Palette.Butter, glyph = Glyph.Menu); Spacer(Modifier.width(10.dp))
                        ButtonHint("X", FolderViews.label(FolderViews.next(shownView)), Palette.Sky); Spacer(Modifier.width(10.dp))
                        if (shownView == FolderViews.GRID && (LocalTightHints.current || Store.settings.look.hintStyle != "words")) ZoomGlyphHint() else {
                            PairHint("L1", "R1", Tx.s(ShoulderJump.label(shownView)), Palette.Sky)
                        }
                        Spacer(Modifier.width(10.dp))
                        if (!sorted && !ScreenRoles.alone && shownView == FolderViews.GRID) { Spacer(Modifier.width(10.dp)); ButtonHint("Y", Tx.s(R.string.grid_hint_hold_move), Palette.Muted, tappable = false) }
                        Spacer(Modifier.width(10.dp)); ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
                    }
                }
            }
            // The Shelf and Case views; a tile being moved or marked shows the grid, where that happens.
            if (shownView != FolderViews.GRID && moving == null && !selecting && IconGrid.moving?.carried != true) {
                val sections = remember(folder, catalog, config) { shelfSections(folder, catalog) }
                val keys = remember(sections) { sections.flatMap { s -> s.items.map { it.key } } }
                view[0] = keys
                owners.clear(); for (s in sections) for (it in s.items) owners[it.key] = s.folderId
                val target = rememberFocusTarget(route, keys)
                val focus: (GridItem) -> Unit = { item -> Selection.follow { IconGrid.spot = item; Selection.current = item.selected } }
                val open: (GridItem) -> Unit = { item -> if (canOpen(item)) { IconGrid.openedFrom = null; item.open() } }
                val long: (GridItem) -> Unit = { item -> IconGrid.openMenu(item.key, owners[item.key] ?: fid) }
                when (shownView) {
                    FolderViews.LIST -> FolderListView(route, sections, target, focus, open, long)
                    FolderViews.CASE -> CartCaseView(route, sections, target, focus, open, long)
                    FolderViews.CAROUSEL -> FolderCarouselView(route, sections, open)
                    else -> BookshelfView(route, sections, target, focus, open, long)
                }
                return@FolderSheet
            }
            owners.clear()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val gap = 22.dp
                // As many 84 dp tiles as fit, or the number across chosen with L1 / R1 (bigger or smaller tiles, never
                // taller than the panel). Big tiles get two lines for their names.
                val auto = ((maxWidth - 40.dp + gap) / (84.dp + gap)).toInt().coerceAtLeast(1)
                IconGrid.folderAutoAcross = auto
                IconGrid.folderMost = ((maxWidth - 40.dp + gap) / (GridScale.LEAST + gap)).toInt().coerceIn(3, 12)
                val cols = folder.across.takeIf { it > 0 } ?: auto
                val wide = if (cols == auto) 84.dp else (maxWidth - 40.dp - gap * (cols - 1)) / cols
                val tile = wide.coerceIn(44.dp, (maxHeight - FocusRoom * 2 - 44.dp).coerceAtLeast(44.dp))
                val lines = if (tile >= 120.dp) 2 else 1
                // No room under the tiles when names are off (Titles): the folder packs its rows closer.
                val labelH = if (!Titles.under(TitleSpot.IconGridFolder)) 0.dp else if (lines == 2) 38.dp else 20.dp
                // One row of empty spots after the last thing inside; moving a tile into it brings the next.
                val present = rememberMade(folder, catalog, IconGridStore.config) { SystemFolders.contents(folder, catalog) }
                val presentSet = remember(present) { present.toHashSet() }
                // Sorted, the folder shows its things packed in that order; the manual order stays underneath.
                val stored = remember(folder.items, folder.lanes, folder.sort, cols, present, catalog) {
                    if (sorted) io.github.zahakj.tandem.data.FolderSort.apply(present, folder.sort) { catalog.sortFacts(it) }
                    else GridSlots.shown(folder.items, folder.lanes, cols, present)
                }
                val slots = moving?.order?.toList() ?: stored
                val count = GridSlots.shownCount(slots, cols, minEmpty = 1)
                val cells = rememberMade(slots, count, catalog, presentSet) {
                    List(count) { i -> slots.getOrNull(i)?.takeIf { it in presentSet }?.let { catalog.item(it) } }
                }
                val keys = remember(cells) { cells.mapIndexed { i, it -> it?.key ?: gapKey(i) } }
                view[0] = keys
                IconGrid.folderShown = remember(slots, presentSet, cols) { GridShown(GridSlots.trim(slots), presentSet, cols) }
                val target = rememberFocusTarget(route, keys)
                val state = rememberGridState()
                val nav = remember(fid) { SlotFocus() }
                // Drops land here too (GridDrag.kt); dragging out past its edge goes back up a level.
                val zone = rememberDropZone(fid, state)
                val density = LocalDensity.current
                androidx.compose.runtime.SideEffect {
                    zone.vertical = true; zone.lanes = cols; zone.keys = keys; zone.owners = IntArray(0)
                    zone.tilePx = with(density) { tile.toPx() }; zone.gapPx = with(density) { gap.toPx() }
                }
                KeepScrollOnReorder(state, keys, 0)
                KeepTileInView(state, keys.indexOf(moving?.takeIf { !it.carried }?.key ?: target), vertical = true, follow = moving != null && !moving.carried, lanes = cols, clear = FocusRoom + LiftedRoom)
                val corner = tile * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f)
                val held = moving != null && !moving.carried
                val reach = rememberLiftReach(state, held)
                // L1 / R1: the tiles glide to their new places and size, as on the home grid (GridGlide.kt).
                val at = keys.indexOf(target)
                val laid = remember(keys, cols, tile, labelH, density, reach) {
                    with(density) {
                        ZoomSpec(keys, cols, true, tile.toPx(), gap.roundToPx(), gap.roundToPx(), (tile + labelH).roundToPx(), (FocusRoom + reach).roundToPx(), room = 40.dp.toPx())
                    }
                }
                val columns = remember { intArrayOf(cols) }
                if (columns[0] != cols) { columns[0] = cols; if (at >= 0) nav.want = at }
                val zoom = rememberTileZoom(state, laid, at, { nav.want })
                WarmCovers(cells, nav, cols, tile, zoom)
                val (overStart, overEnd) = zoom.over
                val place = reorderPlacement(keys, still = zoom.gliding)
                // What's inside rises in one after another as the panel opens (not when scrolled to later).
                val openedAt = remember(fid) { android.os.SystemClock.uptimeMillis() }
                // Held Up / Down: the rows glide after the highlight, as on the home grid (FollowSlots).
                FollowSlots(state, nav, vertical = true, lanes = cols, first = 0, slots = cells.size, pad = 40.dp, follow = moving == null || moving.carried, still = { !zoom.gliding }) { it }
                // A big tile reaches past the panel's side; the fading edges would cut it there.
                val inHand = rememberInHand(held)
                val side = if (inHand) PanelMargin else 0.dp
                // The tile in hand stays over the others until it is down again.
                val lastHeld = remember(fid) { arrayOfNulls<String>(1) }
                if (held) lastHeld[0] = moving?.key
                val front = if (inHand) lastHeld[0] else moving?.key
                // Full page, there is no room past the side: a tile there leans in as it is lifted.
                val slack = ((maxWidth - 40.dp - gap * (cols - 1)) / cols - tile).coerceAtLeast(0.dp) / 2
                val lean = if (full) LiftLean.of(tile, 20.dp + slack, Themes.live.focusScale) else 0.dp
                val mirror = if (isRtl) -1f else 1f
                NoAutoScrolling {
                    LazyVerticalGrid(
                        GridCells.Fixed(cols),
                        Modifier.reachUp(reach, side).fillMaxSize().zoomNudge(!standIn).onGloballyPositioned { zone.coords = it }.fadingEdges(state, dpad = false).onPreviewKeyEvent { e ->
                            LiftRelease.take(e) || moving != null && handleMoveKey(e, cols, vertical = true) || slotKey(e, nav, route, keys, IntArray(0), cols, vertical = true, state::places)
                        }.zoomRoom(zoom, overStart to overEnd, androidx.compose.foundation.gestures.Orientation.Vertical),
                        state = state,
                        contentPadding = with(density) { PaddingValues(start = 20.dp + side, end = 20.dp + side, top = FocusRoom + reach + overStart.toDp(), bottom = FocusRoom + overEnd.toDp()) },
                        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        itemsIndexed(cells, key = { i, _ -> keys[i] }, contentType = { i, it -> cellType(keys[i], it) }) { i, item ->
                            val land = rememberLanding(keys[i])
                            val fresh = remember { android.os.SystemClock.uptimeMillis() - openedAt < 200 }
                            Box(
                                // Tiles glide to new places on the same spring as on the home grid (a bulk move, a sort).
                                (if (isGapKey(keys[i])) Modifier else if (zoom.gliding) Modifier else Modifier.animateItem(fadeInSpec = if (zoom.landing) null else androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), placementSpec = if (land != null) null else place).landed(land)).then(zoom.glides(keys[i], sized = true)).zIndex(if (land != null || keys[i] == front || zoom.gliding && i == nav.want) 1f else 0f).slotFocus(nav, keys[i], i).then(if (fresh) Modifier.riseIn(fid, 0, 18.dp, 0.82f, delayMs = 10L + minOf(i, 6) * 8L, spec = Flair.quick) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item == null) {
                                    val key = keys[i]
                                    val dropHere by remember(key, fid) { androidx.compose.runtime.derivedStateOf { GridDrag.hover(fid, key) > 0 } }
                                    EmptySlot(
                                        tile, corner, labelH, Modifier.takesFocus(route, key, key == target),
                                        onFocus = { Selection.follow(pass = EmptySpotItem::passing) { IconGrid.spot = EmptySpotItem; Selection.current = EmptySpotItem.selected } },
                                        onClick = { IconGrid.openMenu(key, fid) },
                                        hovered = dropHere,
                                    )
                                } else if (item.kind == TileKind.Widget) {
                                    // A widget in a folder takes one spot (GridWidgets.addInFolder).
                                    val w = item.widgetId?.let { Widgets.byId(it) }
                                    if (w != null) GridWidgetCell(
                                        w, io.github.zahakj.tandem.data.GridSpan.ONE, tile, tile + labelH, gap, labelH,
                                        Modifier.takesFocus(route, item.key, item.key == target),
                                        moving = moving?.key == item.key,
                                        onFocus = { Selection.follow { IconGrid.spot = item; Selection.current = item.selected } },
                                    )
                                } else {
                                    val marked by remember(item.key, fid) { androidx.compose.runtime.derivedStateOf { GridSelect.marked(fid, item.key) } }
                                    IconTile(
                                        item, tile, corner, TitleSpot.IconGridFolder, labelLines = lines,
                                        lean = if (cols < 2) 0.dp else when (i % cols) { 0 -> lean * mirror; cols - 1 -> lean * -mirror; else -> 0.dp },
                                        modifier = Modifier.takesFocus(route, item.key, item.key == target),
                                        moving = moving?.key == item.key,
                                        marked = marked,
                                        onFocus = { Selection.follow { IconGrid.spot = item; Selection.current = item.selected } },
                                        onClick = {
                                            when {
                                                GridSelect.on(fid) -> GridSelect.toggle(fid, item.key)
                                                canOpen(item) -> { IconGrid.openedFrom = null; item.open() }
                                            }
                                        },
                                        onLongClick = { if (GridSelect.on(fid)) GridSelect.toggle(fid, item.key) else if (IconGrid.moving == null) holdLift(item.key, fid, IconGrid.folderShown?.takeIf { IconGrid.openFolder == fid }?.slots ?: folder.items) },
                                        dragGrid = fid,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Standing in for an option: looked at, never touched.
            if (standIn) Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
        }
    }
}

/**
 * The rounded panel folders open in, over the grid: a title bar with a back button and the folder's name, room
 * for chips on the right, and the contents. Used for systems and collections too (see [FolderPopupHost]).
 */
@Composable
fun FolderSheet(
    title: String,
    subtitle: String?,
    color: Color,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    /** The folder's own icon, floating in the header (else a dot in its colour). */
    art: TileArt? = null,
    /** The folders above this one, from "Home" down, shown before its name as a breadcrumb (Home › Games › RPGs). */
    trail: List<String> = emptyList(),
    /** Set when [actions] holds buttons ([headerControl]): Up from the content reaches them, Down comes back. */
    header: HeaderFocus? = null,
    /** Full page (FolderOpen): square to the screen edges, opaque, no shadow, the header clear of the status corners. */
    fullscreen: Boolean = false,
    /** Off while a tile is in hand: a big one at the side reaches a little past the panel, ring and all. */
    clips: Boolean = true,
    /** With one screen, the buttons along its foot (B is added); null: those of the tile highlighted. */
    foot: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val layer = LocalLayer.current
    DisposableEffect(layer) {
        GameSoundbites.folderLayer = layer
        onDispose { if (GameSoundbites.folderLayer === layer) GameSoundbites.folderLayer = null }
    }
    Column(
        Modifier.fillMaxSize()
            .then(if (fullscreen) Modifier else Modifier.graphicsLayer { shape = SheetShape; clip = clips; shadowElevation = 24f * density })
            .background(if (fullscreen) Palette.Night.copy(alpha = 1f) else Palette.Card.copy(alpha = 0.97f), if (fullscreen) RectangleShape else SheetShape).swallowTaps(),
    ) {
        val edge = if (fullscreen) 28.dp else 14.dp
        val note = ToastPlace.rememberSpot()
        Row(Modifier.fillMaxWidth().padding(start = edge, end = edge + 2.dp, top = if (fullscreen) FocusRoom + 8.dp else FocusRoom, bottom = 2.dp).onGloballyPositioned { note.header = it.boundsInRoot() }, verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(BarShape).background(Palette.CardHigh).swallowTaps(onBack).padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // B is said with the others: at the foot with one screen, else by the details' one.
                BackArrow(Palette.Text, Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            if (art != null) {
                // Rounded like the tile on Home, not a fixed 10 dp: icon-pack art carries its own frame near its
                // edges, and a rounder clip than the tile's cut that frame off at the corners.
                val roundness = Store.settings.look.gridRoundness.coerceIn(0f, 0.5f)
                val artShape = remember(roundness) { RoundedCornerShape(androidx.compose.foundation.shape.CornerSize(roundness * 100f)) }
                Box(
                    // In place with the name: coming in after it, the name stood alone for a moment.
                    Modifier.size(38.dp).floating(title.hashCode(), bob = 2.5.dp)
                        .graphicsLayer { shape = artShape; clip = true; shadowElevation = 8f * density; spotShadowColor = color },
                ) { TileArtView(art, 38.dp) }
                Spacer(Modifier.width(10.dp))
            } else {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(8.dp))
            }
            Column(
                Modifier.weight(1f).onGloballyPositioned { note.name = it.boundsInRoot() }.yieldsToToast(ToastPlace.now === note),
            ) {
                // The folders above, shortened, before its name: they give way, the name itself is always there whole.
                val above = remember(trail) { trail.joinToString("  ›  ") { t -> if (t.length > 14) t.take(13).trimEnd() + "…" else t } }
                val small = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize)
                Row {
                    if (trail.isNotEmpty()) {
                        Text(above, Modifier.weight(1f, fill = false).alignByBaseline(), style = small, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(CRUMB, Modifier.alignByBaseline(), style = small, color = Palette.Muted, maxLines = 1)
                    }
                    Text(title, Modifier.alignByBaseline().testTag(FOLDER_NAME_TAG), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            // They stand aside too when a message needs their place.
            Row((if (header != null) Modifier.headerFocus(header) else Modifier).yieldsToToast(note.wide && ToastPlace.now === note), verticalAlignment = Alignment.CenterVertically) { actions() }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
        // With no other screen its buttons are along its foot.
        if (ScreenRoles.alone) OneFootRow(true, Modifier.fillMaxWidth().padding(bottom = 4.dp).height(OneFoot.room).awayUnderOthers(layer), foot)
    }
}

/** Between a folder and the one in it; its spaces count at the ends of a text too. */
private const val CRUMB = "\u00A0\u00A0›\u00A0\u00A0"

/** The open folder's name in its header. */
internal const val FOLDER_NAME_TAG = "folder-name"

private val SheetShape = RoundedCornerShape(30.dp)

@Composable
private fun BackArrow(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val s = w * 0.12f
        drawLine(color, Offset(w * 0.15f, w / 2), Offset(w * 0.85f, w / 2), s, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, w / 2), Offset(w * 0.45f, w * 0.2f), s, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, w / 2), Offset(w * 0.45f, w * 0.8f), s, StrokeCap.Round)
    }
}

// --- Adding things -----------------------------------------------------------------------------------------------

/** Whether [key] is the kind of thing Add here › [filter] lists (null: anything). */
/** Add to home showing the widgets instead of tiles (X, Start › New › Widget…). */
internal const val WIDGETS = "widget"

private fun addKind(key: String, filter: String?): Boolean = when (filter) {
    "system" -> key.startsWith("s:")
    "collection" -> key.startsWith("col:") || key == "genres" || key.startsWith("genre:")
    "app" -> key == "allapps" || key.startsWith("app:") && !key.startsWith("app:tandem:")
    "tandem" -> key.startsWith("tandem:")
    else -> true
}

/** The add panel's title and what it says when there is nothing left to add. */
private fun addWords(filter: String?, here: Boolean): Pair<String, String> = when (filter) {
    "system" -> Tx.s(R.string.grid_add_system) to Tx.s(R.string.grid_add_system_none)
    "collection" -> Tx.s(R.string.grid_add_collection) to Tx.s(R.string.grid_add_collection_none)
    "app" -> Tx.s(R.string.grid_add_app) to Tx.s(R.string.grid_add_app_none)
    "tandem" -> Tx.s(R.string.grid_add_tandem) to Tx.s(R.string.grid_add_tandem_none)
    WIDGETS -> Tx.s(R.string.grid_spot_add_widget) to Tx.s(R.string.grid_add_none)
    else -> Tx.s(if (here) R.string.grid_add_spot else R.string.grid_add_home) to Tx.s(R.string.grid_add_none)
}

/** Y › Add to home: systems and collections taken off, genres, the apps drawer, and any app. A adds, B closes. */
@Composable
private fun AddToHomePanel(catalog: GridCatalog, onHome: Set<String>) {
    val ctx = LocalContext.current
    val visible = IconGrid.adding
    PanelGuard(visible)
    // X: the things to add, or the widgets (every kind, in its sizes: issue #68). A filtered panel (System…, App…) keeps its kind.
    InterceptButtons(visible) { b ->
        val f = IconGrid.addFilter
        if (b == Button.X && (f == null || f == WIDGETS)) { IconGrid.addFilter = if (f == WIDGETS) null else WIDGETS; Sounds.page() }
        true
    }
    val close: () -> Unit = { IconGrid.adding = false; IconGrid.addAt = null; IconGrid.addFrom = 0; Nav.focusTick++ }
    // From an empty spot's Add here: the pick goes in that slot, and the panel closes on it.
    val spot = IconGrid.addAt
    // Add here › System…, App…: only that kind of thing.
    val filter = IconGrid.addFilter
    OverlayPanel(visible, onClose = close) {
        val apps by produceState<List<AppEntry>?>(null) { value = withContext(Dispatchers.IO) { Dock.allApps(ctx) } }
        // What the grid it adds to shows already: the home grid's tiles, or the folder's (folders hold shortcuts, so
        // something in another folder can still be added).
        val addInto = spot?.folder
        val config = IconGridStore.config
        val here = remember(onHome, addInto, config) { if (addInto == null) onHome else IconGridStore.folder(addInto)?.items.orEmpty().toHashSet() }
        val keys = remember(catalog, here, apps, filter) {
            (catalog.addable(here) + apps.orEmpty().map { "app:${it.pkg}" }.filter { it !in here }).filter { addKind(it, filter) }
        }
        val items = remember(keys, catalog) { keys.mapNotNull { catalog.item(it) } }
        val route = IconGrid.ADD_ROUTE
        val target = rememberFocusTarget(route, items.map { it.key })
        val (title, none) = addWords(filter, spot != null)
        val waiting = apps == null && (filter == null || filter == "app")
        val buttons: @Composable RowScope.() -> Unit = {
            ButtonHint("A", Tx.s(R.string.grid_pick_hint_add), Palette.Mint)
            if (filter == null || filter == WIDGETS) {
                Spacer(Modifier.width(10.dp))
                ButtonHint("X", Tx.s(if (filter == WIDGETS) R.string.grid_add_tiles_tab else R.string.grid_add_widgets_tab), Palette.Sky, onClick = {
                    IconGrid.addFilter = if (filter == WIDGETS) null else WIDGETS; Sounds.page()
                })
            }
        }
        FolderSheet(title, when { filter == WIDGETS -> Tx.s(R.string.grid_add_widget_sizes); waiting -> Tx.s(R.string.grid_add_gathering); else -> Tx.p(R.plurals.grid_add_things, items.size) }, Palette.Mint, onBack = close, art = TileArt.Tandem(TIcon.NewBox, Palette.Mint), actions = { if (!ScreenRoles.alone) { buttons(); ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender) } }, foot = buttons) {
            if (filter == WIDGETS) {
                WidgetAddList(spot, IconGrid.addFrom, close)
                return@FolderSheet
            }
            if (items.isEmpty() && !waiting) {
                PipNote(Tx.s(R.string.grid_add_nothing_left), none, mood = 1, modifier = Modifier.align(Alignment.Center))
            } else {
                val state = rememberGridState()
                KeepTileInView(state, items.indexOfFirst { it.key == target }, vertical = true)
                PaddedScrolling {
                    LazyVerticalGrid(
                        GridCells.Adaptive(96.dp),
                        Modifier.fillMaxSize().fadingEdges(state),
                        state = state,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = FocusRoom),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(items, key = { _, it -> it.key }) { _, item ->
                            Box(contentAlignment = Alignment.TopCenter) {
                                IconTile(
                                    item, 76.dp, 76.dp * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f), TitleSpot.Picker, labelLines = 2,
                                    modifier = Modifier.takesFocus(route, item.key, item.key == target),
                                    onFocus = { IconGrid.spot = item; Selection.current = item.selected },
                                    onClick = add@{
                                        val at = IconGrid.addAt
                                        if (at != null) {
                                            val into = at.folder
                                            if (into == null) IconGridStore.addAt(item.key, item.default, homeShown(), at.index)
                                            else IconGrid.folderShown?.let { s ->
                                                suggestForFirst(ctx, into, item)
                                                IconGridStore.addToFolder(item.key, into, at.index, s)
                                            }
                                            FocusMemory.remember(if (into == null) Route.Home.key else IconGrid.folderRoute(into), item.key)
                                            close()
                                            Sounds.confirm()
                                            Toasts.show(Tx.s(if (into == null) R.string.grid_add_done_home else R.string.grid_add_done_folder, item.title))
                                            return@add
                                        }
                                        IconGridStore.add(item.key, item.default)
                                        if (item.key !in IconGridStore.config.order && IconGridStore.config.order.isNotEmpty()) {
                                            IconGridStore.setOrder(IconGridStore.config.order + item.key)
                                        }
                                        Sounds.confirm()
                                        Toasts.show(Tx.s(R.string.grid_add_done_home, item.title))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Game menu helper: is this game pinned to the icon grid? */
fun isPinnedToHome(game: Game): Boolean {
    val k = "game:${game.key}"
    return k in IconGridStore.config.added || IconGridStore.inFolders().contains(k)
}

/** Game menu: pin a game to the icon grid, or take it off. */
fun togglePinToHome(game: Game) {
    val k = "game:${game.key}"
    if (isPinnedToHome(game)) {
        IconGridStore.remove(k, default = false)
        Toasts.show(Tx.s(R.string.grid_unpinned))
    } else {
        IconGridStore.add(k, default = false)
        Toasts.show(Tx.s(R.string.grid_pinned))
    }
}

/** The icon grid tile that opens [r] ("s:gba", "col:fav", "genres"...), or null. */
fun homeTileKey(r: Route): String? = when (r) {
    is Route.System -> if (r.folder == null) "s:${r.platformId}" else null
    is Route.Collection -> if (r.id.startsWith("genre:")) r.id else "col:${r.id}"
    Route.Genres -> "genres"
    else -> null
}

/** The icon a folder popup shows in its header: the same art as its tile on the icon grid. Left behind, the grid no longer follows the look: other homes don't ask it. */
fun folderArtFor(r: Route): TileArt? {
    homeTileKey(r)?.takeIf { IconGrid.enabled }?.let { k -> IconGrid.menuData?.first?.item(k)?.art?.let { return it } }
    return when (r) {
        is Route.System -> IconPacks.systemIcon(r.platformId)?.let { TileArt.Picture(it) }
            ?: Libraries.byId(r.platformId)?.platform?.let { plainSystemArt(it.id, it.shortName, SystemColors.of(it.id)) }
        Route.Genres -> TileArt.Tandem(TIcon.Genres, Palette.Sky)
        else -> null
    }
}

/**
 * The bottom screen's header over the grid (screens swapped): Pip, and the highlighted item's name, kind and count
 * or play time, cross-fading as you move, like the 3DS bottom screen gives the top line to what you're on. What it is
 * about stands whole on the screen above: here it would only be cut short.
 */
@Composable
private fun BottomGridHeader(modifier: Modifier) {
    val item = IconGrid.spot
    Row(modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Pip(40.dp)
        Spacer(Modifier.width(12.dp))
        KeyedContent(
            item, Modifier.weight(1f), contentKey = { it?.key },
            // The old name has gone before the new one comes: never two over each other.
            transitionSpec = { (fadeIn(if (Motion.style == AnimationStyle.Off) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(150, delayMillis = 70)) + slideInVertically { it / 4 }) togetherWith fadeOut(Motion.fade(70)) using null },
            label = "bottom-grid-name",
        ) { it ->
            Column {
                Text(
                    it?.let { i -> NewWrap.name(i.game, i.title) } ?: Tx.s(R.string.grid_trail_home), style = MaterialTheme.typography.titleLarge.onArtInk(), color = Palette.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val line = listOfNotNull(it?.type, it?.detail?.takeIf { d -> d.isNotBlank() }).joinParts()
                if (line.isNotEmpty()) Text(
                    line, style = MaterialTheme.typography.labelLarge,
                    color = it?.color?.let { c -> lerp(c, Palette.Text, 0.45f) } ?: Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Keeps the grid where it is when its tiles change places ([keys], lazy index [off] for slot 0). A lazy grid holds on
 * to its first visible item by key, so a tile moved off the first column (a swap in move mode, a drop) dragged the
 * whole grid a column along after it, as if everything had reflowed. Here the position stays by index instead: only
 * the tiles that moved move.
 */
@Composable
private fun KeepScrollOnReorder(state: LazyGridState, keys: List<String>, off: Int) {
    val last = remember { arrayOfNulls<List<String>>(1) }
    // After the change is applied and before the grid measures it (as KeepZoomAnchor).
    androidx.compose.runtime.SideEffect {
        val prev = last[0]
        last[0] = keys
        if (prev == null || prev === keys) return@SideEffect
        val first = state.firstVisibleItemIndex
        val k = prev.getOrNull(first - off) ?: return@SideEffect
        if (keys.getOrNull(first - off) != k) state.requestScrollToItem(first, state.firstVisibleItemScrollOffset)
    }
}

/**
 * A drops the moving tile after a rest armed a folder (GridDrop): into the folder it rests on, or a new folder of the
 * two (named first). False when nothing is armed: a plain drop (a swap).
 */
private fun dropMoveIntoFolder(mv: MovingTile): Boolean {
    val act = mv.dwellAct?.takeIf { mv.armed } ?: return false
    val other = mv.dwellKey ?: return false
    val name = IconGrid.menuData?.first?.item(mv.key)?.let { NewWrap.name(it.game, it.title) }
    IconGrid.moving = null
    Feel.thump()
    when (act) {
        io.github.zahakj.tandem.data.GridDrop.Action.INTO_FOLDER -> {
            val fid = io.github.zahakj.tandem.data.GridTree.folderOfTile(IconGridStore.config, other) ?: return true
            GridUndoUi.run(GridDrag.movedInto(name, IconGridStore.folder(fid)?.name)) { IconGridStore.moveIntoFolder(mv.key, mv.folder, fid) }
            FocusMemory.remember(routeFor(mv.folder), other)
            Nav.focusTick++
            Sounds.confirm()
        }
        io.github.zahakj.tandem.data.GridDrop.Action.NEW_FOLDER ->
            GridDrag.makeFolder(mv.key, other, mv.folder, mv.folder, IconGrid.menuData?.first?.item(mv.key))
        else -> { Nav.focusTick++; Sounds.back() }
    }
    return true
}

/**
 * Holding A on a grid widget lifts it into move mode ([onLong]), as on a tile. Watched ahead of the widget (which
 * takes A itself, as a click on its release): a short press still reaches the widget, and once it lifts, the grid's
 * move keys take the release.
 */
@Composable
internal fun Modifier.holdToLift(onLong: () -> Unit): Modifier {
    val latest by androidx.compose.runtime.rememberUpdatedState(onLong)
    val timer = remember { arrayOfNulls<Runnable>(1) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { timer[0]?.let(longPressHandler::removeCallbacks) } }
    return this.onPreviewKeyEvent { e ->
        val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
        if (!select) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
            timer[0]?.let(longPressHandler::removeCallbacks)
            val stands = pressStands()
            timer[0] = Runnable { timer[0] = null; if (stands()) latest() }.also { longPressHandler.postDelayed(it, LongPressMs) }
        } else if (e.type == KeyEventType.KeyUp) {
            timer[0]?.let(longPressHandler::removeCallbacks)
            timer[0] = null
        }
        false
    }
}

/**
 * The A that lifted a tile or widget by being held ([holdLift]): its key repeats and release belong to the lift, so
 * whatever ends it (a drop, a folder, B to cancel) the release never reaches the item as a click. A new press of A
 * means that one ended unseen (another window took it): it goes through as normal.
 */
internal object LiftRelease {
    var pending = false

    /** True when this select-key event ([down]: KeyDown, with [repeat]) is the lifting press's own and is swallowed. */
    fun take(down: Boolean, repeat: Int): Boolean {
        if (!pending) return false
        if (down && repeat == 0) { pending = false; return false }
        if (!down) pending = false
        return true
    }

    fun take(e: KeyEvent): Boolean {
        val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
        if (!select) return false
        // While the move is still on, its own keys (handleMoveKey) see the release first: drop on letting go.
        if (IconGrid.moving != null) return false
        return take(e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount)
    }
}

/** One row steps back while the highlight is in the dock, so the name under it isn't taken for the middle tile's. */
@Composable
private fun DimmedInDock(row: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val back by remember(row) { androidx.compose.runtime.derivedStateOf { row && IconGrid.inDock } }
    val dim = animateFloatAsState(if (back) 0.45f else 1f, Motion.fade(if (back) 160 else 120), label = "row-in-dock")
    Box(modifier.fillMaxSize().graphicsLayer { alpha = dim.value }, contentAlignment = if (row) Alignment.TopCenter else Alignment.Center) { content() }
}
