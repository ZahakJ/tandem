package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OwnPlace
import io.github.zahakj.tandem.data.OwnPlaces
import io.github.zahakj.tandem.data.Store

/** Where Tandem's own apps stand now, and moving one (the rules are data/OwnPlaces.kt). In the Studio a change is part of its draft. */
object OwnApps {
    fun state(ctx: Context? = null): OwnPlaces.State {
        val look = Store.settings.look
        val home = HomeStore.settings
        val grid = IconGridStore.config
        return OwnPlaces.State(
            barOn = look.systemBar, icons = look.barIcons, barHidden = look.barHidden, line = look.barLine,
            // The dock Tandem starts with has the Handbook; the whole of it is asked for only where the dock changes.
            dock = home.dock ?: ctx?.let { Dock.pinned(it) } ?: listOf(OwnPlaces.key(HandbookUi.ID)), dockOn = Dock.shownNow(),
            added = grid.added, hidden = grid.hidden, order = grid.order, shop = io.github.zahakj.tandem.remote.PcGames.on,
        )
    }

    /** Whether the home in use has a place for apps. The Library with games in it is a list of them, and nothing else; Orbit can be set to hold no apps. */
    fun spots(): Boolean = when (Store.settings.look.homeLayout) {
        "list" -> false
        "orbit" -> Store.settings.look.orbitGroups == "all"
        else -> true
    }

    /** How many of them there are to place. */
    fun count(): Int = state().let { s -> OwnPlaces.ALL.count(s::there) }

    fun bar(): List<String> = OwnPlaces.bar(state(), spots())

    /** The apps on the home, for a layout that shows them. */
    fun home(): List<BuiltInApp> = OwnPlaces.home(state()).mapNotNull(BuiltInApps::byId)

    fun offered(): List<OwnPlace> = OwnPlaces.offered(state(), spots())

    fun places(id: String): Set<OwnPlace> = OwnPlaces.places(state(), id, spots())

    fun name(p: OwnPlace): String = Tx.s(
        when (p) {
            OwnPlace.Bar -> R.string.studio_part_topbar
            OwnPlace.Home -> R.string.look_place_home
            OwnPlace.Dock -> R.string.studio_part_dock
            OwnPlace.Start -> R.string.look_place_start
        },
    )

    fun glyph(p: OwnPlace): Glyph = when (p) {
        OwnPlace.Bar -> Glyph.TopScreen
        OwnPlace.Home -> Glyph.Home
        OwnPlace.Dock -> Glyph.Dock
        OwnPlace.Start -> Glyph.Menu
    }

    fun move(ctx: Context, id: String, to: OwnPlace) = put(ctx) { OwnPlaces.move(it, id, to) }

    /** Bar icons put one down: [id] goes to its place on [b], and the bar has [b]'s order. */
    internal fun keep(ctx: Context, id: String, b: io.github.zahakj.tandem.data.BarBoard) {
        val to = b.place(id) ?: return
        val s = spots()
        put(ctx) { was -> OwnPlaces.arrange(if (to in OwnPlaces.places(was, id, s)) was else OwnPlaces.move(was, id, to), b.bar, s) }
    }

    /** One place along the bar, the dock or the home's apps, wherever [id] is; false when it can't go further. */
    fun along(ctx: Context, id: String, by: Int): Boolean {
        val before = state(ctx)
        when {
            OwnPlace.Dock in places(id) -> Dock.move(ctx, OwnPlaces.key(id), by)
            OwnPlace.Bar in places(id) -> put(ctx) { OwnPlaces.along(it, id, by, spots()) }
            OwnPlace.Home in places(id) -> put(ctx) { OwnPlaces.alongHome(it, id, by) }
        }
        return state(ctx) != before
    }

    private fun put(ctx: Context, change: (OwnPlaces.State) -> OwnPlaces.State) {
        val was = state(ctx)
        val now = change(was)
        if (now == was) return
        if (now.icons != was.icons) Store.updateSettings { it.copy(look = it.look.copy(barIcons = now.bar, barHidden = OwnPlaces.oldHidden(now.bar))) }
        if (now.line != was.line) Store.updateSettings { it.copy(look = it.look.copy(barLine = now.line)) }
        if (now.dock != was.dock) HomeStore.updateSettings { it.copy(dock = now.dock) }
        if (now.added != was.added || now.hidden != was.hidden || now.order != was.order)
            IconGridStore.update { it.copy(added = now.added, hidden = now.hidden, order = now.order) }
    }

    /** Once, for a home from before each app had one place ([OwnPlaces.tidy]). */
    fun tidy(ctx: Context) {
        val was = IconGridStore.config
        joined(ctx)
        if (IconGridStore.config.own >= OwnPlaces.VERSION) return
        val imported = CocoonSetup.imported(ctx).mapTo(HashSet(), io.github.zahakj.tandem.data.OwnIds::tile)
        IconGridStore.update { OwnPlaces.tidy(it, state(ctx), imported) }
        CocoonSetup.tidied(ctx, was, IconGridStore.config)
    }

    /** What is still kept under an app's old id, a restored backup's too ([io.github.zahakj.tandem.data.OwnIds]). */
    private fun joined(ctx: Context) {
        val ids = io.github.zahakj.tandem.data.OwnIds
        val was = state(ctx)
        val now = ids.state(was, first = IconGridStore.config.own < OwnPlaces.VERSION)
        if (now.icons != was.icons || now.barHidden != was.barHidden) Store.updateSettings { it.copy(look = it.look.copy(barIcons = now.icons, barHidden = now.barHidden)) }
        if (now.dock != was.dock) HomeStore.updateSettings { it.copy(dock = now.dock) }
        val c = IconGridStore.config
        val next = c.copy(added = now.added, hidden = now.hidden, order = now.order, folders = ids.folders(c.folders), styles = ids.styles(c.styles))
        if (next != c) IconGridStore.update { next }
    }

    /** Y › Place: the four places, the one it is in ticked. Choosing one takes it from where it was. */
    fun placeAction(ctx: Context, id: String): MenuAction {
        val here = places(id)
        val all = offered()
        fun go(p: OwnPlace) {
            // Asked anew: it may have moved since the menu came up.
            if (places(id) == setOf(p)) return
            if (p == OwnPlace.Bar && !OwnPlaces.roomInBar(state(), id, spots())) { Sounds.error(); Toasts.show(Tx.s(R.string.look_place_full)); return }
            move(ctx, id, p)
            follow(id, p)
        }
        return MenuAction(
            "place", Tx.s(R.string.look_place_title), Glyph.Move, Palette.Butter, value = Tx.list(OwnPlace.entries.filter { it in here }.map(::name)),
            help = Tx.s(R.string.look_place_help),
            choices = all.map { p -> MenuChoice(name(p), p in here, glyph = glyph(p)) { go(p) } },
        ) {}
    }

    /**
     * From the home, the menu closes and the highlight goes along to where [id] stands now: the icon its menu was lifted
     * from is gone, and what moved up into that spot showed cut in two behind the menu. The apps' own list keeps its icon.
     */
    private fun follow(id: String, to: OwnPlace) {
        if (Panels.apps || Nav.route != Route.Home) return
        TopBarFocus.returnTo = id.takeIf { to == OwnPlace.Bar }
        when (to) {
            OwnPlace.Home -> FocusMemory.remember(Route.Home.key, OwnPlaces.key(id))
            OwnPlace.Dock -> FocusMemory.remember(Route.Home.key, "app:" + OwnPlaces.key(id))
            else -> {}
        }
        if (IconGrid.menu != null) IconGrid.closeMenu()
        if (Panels.appMenu != null) Panels.closeAppMenu()
    }

    /** Move one along, for the Y menu of an icon in the bar. */
    internal fun moveActions(ctx: Context, id: String, ways: MoveWays): List<MenuAction> = if (places(id) != setOf(OwnPlace.Bar)) emptyList() else {
        val s = state(ctx); val spots = spots()
        ways.actions({ by -> OwnPlaces.along(s, id, by, spots) != s }) { by -> if (!along(ctx, id, by)) Sounds.error() }
    }
}

/**
 * Move left and Move right of one Y menu, for an icon in the bar or the dock: each only where there is a way to go. One
 * that was there stays while the menu is open, so the row under the highlight never goes from under it: pressed at the
 * end, it only says so.
 */
internal class MoveWays {
    private val had = HashSet<Int>()

    /**
     * Towards the start and the end: Left and Right in English, "earlier" and "later" in Arabic, where both run from the
     * right; the arrows point the way the icon goes (the signs mirror by themselves).
     */
    fun actions(can: (Int) -> Boolean, go: (Int) -> Unit): List<MenuAction> = listOf(-1, 1).filter { by -> if (can(by)) had += by; by in had }.map { by ->
        if (by < 0) MenuAction("left", Tx.s(R.string.menus_app_move_left), Glyph.Back, Palette.Sky, value = if (rtlNow) "▶" else "◀") { go(by) }
        else MenuAction("right", Tx.s(R.string.menus_app_move_right), Glyph.Forward, Palette.Sky, value = if (rtlNow) "◀" else "▶") { go(by) }
    }
}

/** While the card of an own app has the highlight, Y is that app's menu. */
internal fun Modifier.ownAppMenu(key: String): Modifier = onFocusChanged {
    if (it.isFocused) Panels.focusedApp = key else if (Panels.focusedApp == key) Panels.focusedApp = null
}

/** One of Tandem's own apps among a home's cards: its picture, and its name along the foot. */
@Composable
internal fun OwnAppCard(app: BuiltInApp, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    FocusCard(modifier.ownAppMenu(app.key), glow = app.color, onFocus = onFocus, entry = true, onClick = onClick) { OwnAppFace(app) }
}

@Composable
internal fun OwnAppFace(app: BuiltInApp) = Box(Modifier.fillMaxSize()) {
    TandemIconTile(app.icon, app.color)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.4f).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))))
    Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp)) {
        FitText(app.title, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = Color.White).onArt(), minScale = 0.7f)
    }
}

/** What the home says is highlighted while one of its own apps is. */
internal fun BuiltInApp.onHomeSelected(): Selected = Selected.App(key)
