package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store

/**
 * An option that changes nothing on the home (Games view, Grid size, Card shape: they act inside a system) is shown
 * where it does act: while it is highlighted or held, the place a system's games open in on this home stands on the
 * home's screen, and every value tried is seen there for real. It is that place itself, opened the way this layout
 * and these settings open it: the folder panel (FolderPopupHost), a folder of the icon grid (HomeFolderPanel), the page
 * with its bar and its name (the page turn in App.kt), or the Console's world. Nothing is opened for it: the panel is
 * drawn, and that is all. The home comes back with the next option.
 */
internal object StudioPlace {
    enum class How { Popup, Folder, Page, World }

    /** What stands in ([route], or the icon grid's folder [folder]) and as what. */
    class At(val route: Route, val how: How, val folder: String? = null)

    /** The row highlighted or held shows inside a system, not on this home. */
    fun onPages(): Boolean {
        if (!Studio.showing || !Studio.onBoard) return false
        if (Studio.tab != Studio.Tab.Parts && Studio.tab != Studio.Tab.Tune) return false
        val en = Studio.row()?.en ?: return false
        return StudioPlan.place(en, Studio.state()) == StudioPlan.Place.Pages
    }

    /** What stands in now, or null: the home shows. */
    fun at(): At? = if (Studio.open && onPages()) target() else null

    /** The folder panel's route while it stands in. */
    fun popup(): Route? = at()?.takeIf { it.how == How.Popup }?.route

    /** The icon grid's folder that shows while it stands in. */
    fun folder(): String? = at()?.takeIf { it.how == How.Folder }?.folder

    /** The page that shows in the home's stead while it stands in. */
    fun page(): Route? = at()?.takeIf { it.how == How.Page }?.route

    /** The system whose world the Console shows while it stands in. */
    fun world(): String? = at()?.takeIf { it.how == How.World }?.let { (it.route as? Route.System)?.platformId }

    /** Whether a place stands in (the Studio's own tests). */
    val up: Boolean get() = at() != null

    /** The world the Console was put in for this, to take it out of again. */
    internal var stoodIn: String? = null

    private var keys: List<Any?> = emptyList()
    private var kept: At? = null

    /**
     * The place, worked out once per library and way of opening: the system with the most games to show, so sizes and
     * shapes fill more than a row where they can. On the icon grid a system opens as a folder of icons, which these
     * options leave alone, so it is a system kept as a plain list, else the fullest collection (both open in the folder
     * panel, where the options act). Games view is the one that folders of icons go by too: it is shown in a game
     * system ([gridSystem]). When that one opens in the folder panel, the others are shown in it as well.
     */
    private fun target(): At? {
        val look = Store.settings.look
        // Only what says how a system opens is shown in the Console's world; the rest act on the page of games.
        val world = look.homeLayout == "console" && look.openView == "world" && Studio.row()?.en in inWorld
        // The library, its details and the plain systems by identity (they are replaced, never changed), the rest by value.
        val folder = look.homeLayout == "grid" && Studio.row()?.en == "Games view"
        val iconArt = Studio.row()?.en == "Icon art"
        val now = listOf(Libraries.all, Store.meta, IconGridStore.config.plainSystems, if (look.homeLayout == "grid") IconGridStore.config.folders else null, Privacy.view, look.homeLayout, world, folder, FolderOpen.style(), iconArt)
        if (now.size == keys.size && now.indices.all { i -> if (i < 4) now[i] === keys[i] else now[i] == keys[i] }) return kept
        keys = now
        kept = if (folder) gridSystem() else find(look.homeLayout, world, iconArt)
        return kept
    }

    private val inWorld = setOf("Games view", "Systems open on")

    /**
     * Where Games view is shown on the icon grid: a game system, never a folder of apps or one made by hand, and never
     * a hidden one. The systems go by how many of their games have box art (a view is seen best on covers); the first
     * that can show the setting is the one: its folder of icons when it has one that follows the setting, the folder
     * panel when it has none yet. One whose folder keeps a view of its own would show no change, so the next is asked.
     * None at all: null, and the home stays, with the options' own drawings.
     */
    private fun gridSystem(): At? = pickSystem(
        Libraries.all.orEmpty()
            .filter { !io.github.zahakj.tandem.HiddenFolders.isHidden(it.platform.id, null) }
            .map { lib -> val games = Collections.visible(lib.gamesIn(null)); Triple(lib.platform.id, games.count { lib.box(it) != null }, games.size) },
        IconGridStore.config.folders.filter { it.system != null }.associateBy { it.system!! },
    ) { Privacy.canShowHomeFolder(it) }

    /**
     * The rule of [gridSystem], on plain values: [systems] as (platform id, games with box art, games), the systems'
     * [folders] by platform id, and whether a folder may be [shown].
     */
    internal fun pickSystem(systems: List<Triple<String, Int, Int>>, folders: Map<String, io.github.zahakj.tandem.data.HomeFolder>, shown: (io.github.zahakj.tandem.data.HomeFolder) -> Boolean): At? {
        for ((id, _, games) in systems.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third })) {
            if (games == 0) continue
            val f = folders[id] ?: return At(Route.System(id, null), How.Popup)
            if (f.hidden || !shown(f) || f.view != null) continue
            return At(Route.Home, How.Folder, f.id)
        }
        return null
    }

    private fun find(layout: String, world: Boolean, iconArt: Boolean): At? {
        val systems = Libraries.all.orEmpty().map { it.platform.id to Collections.visible(it.gamesIn(null)).size }.filter { it.second > 0 }
        fun fullest(of: List<Pair<String, Int>>) = of.maxByOrNull { it.second }?.first?.let { Route.System(it, null) }
        if (layout == "grid") {
            // Games view stands in the folder panel already: the same one, so going along the options changes nothing.
            gridSystem()?.takeIf { it.how == How.Popup }?.let { return it }
            val plain = IconGridStore.config.plainSystems
            val route = fullest(systems.filter { it.first in plain })
                ?: Collections.home().filter { it.games.isNotEmpty() }.maxByOrNull { it.games.size }?.let { Route.Collection(it.id) }
                ?: fullest(systems)
            return route?.let { At(it, How.Popup) }
        }
        val system = fullest(systems) ?: return null
        return when {
            world -> At(system, How.World)
            // Orbit opens its systems as folders do (openFolder); the other homes open the page. A system's icon is on the panel alone.
            (layout == "orbit" || iconArt) && FolderOpen.style() == FolderOpen.POPUP -> At(system, How.Popup)
            else -> At(system, How.Page)
        }
    }
}

/** The page on show: the one a Studio option stands in ([StudioPlace.page]) while it does, else where Tandem is. */
internal fun shownRoute(): Route = StudioPlace.page() ?: Nav.route
