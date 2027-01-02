package io.github.zahakj.tandem.ui

import androidx.annotation.StringRes
import io.github.zahakj.tandem.R

/*
 * Where every row about how Tandem looks goes in the Studio (Studio.kt): plain data, as SettingsPlan is, so a test can
 * check it. The Studio points at parts of the home ([Spot]); each part holds the rows that change it, picked from the
 * features' rows by group and label like a Settings page's. A few rows of a Settings page show on a part too
 * ([Spot.mirrors]): they stay on their page, where search finds them.
 *
 * The parts are one strip, in the order of [spots]: as they lie on a home from its top down, then the ones that are
 * everywhere. The D-pad moves along it and round its ends ([moveSpot]), so with nine parts any one is four presses
 * away at most (StudioPlanTest). A part's rows are a board three wide that wraps ([moveKnob]).
 */
object StudioPlan {
    class Spot(
        val id: String,
        @StringRes val name: Int,
        val glyph: Glyph,
        val picks: List<SettingsPlan.Pick>,
        val mirrors: Set<SettingsPlan.Pick> = emptySet(),
    )

    private fun p(section: String, vararg labels: String) = labels.map { SettingsPlan.Pick(section, it) }
    private fun on(layout: String, section: String, vararg labels: String) = labels.map { SettingsPlan.Pick(section, it, layout) }

    const val COLUMNS = 3

    /** What the deck says about a row in place of its Settings help, by label: the Studio's buttons do other things. */
    val help: Map<String, Int> = mapOf("Accent color" to R.string.studio_help_accent)

    private val inLists = setOf("Games view", "Grid size", "Card shape", "Keep cover proportions")

    /**
     * Where [en] acts when that is not where its help says: on the icon grid a system opens as a folder of icons, so
     * the options for a list of games are for collections and for systems kept as plain lists.
     */
    fun where(en: String, layout: String): Int? = when {
        layout != "grid" || en !in inLists -> null
        // The icon grid's own folders go by this one too.
        en == "Games view" -> R.string.look_games_view_help_grid
        else -> R.string.studio_where_lists
    }

    /** The ids of the two tabs that are boards of rows without a part. */
    const val TUNE = "#tune"
    const val SHARE = "#share"

    const val START = "tiles"

    private val sounds = p("Sound & music", "UI sounds", "Music", "Sound volume", "Music volume")
    private val otherScreen = on("grid", "Icon grid", "Other screen") + on("other", "Bottom screen", "Style") + p("Widgets", "Bottom screen when idle")

    /** Where the home's hints stand: with the buttons in Settings too. */
    private val hints = p("Controls", "Button hints") + on("grid", "Top bar", "Zoom hint")

    /** The bottom screen during a game, from its pieces (InGameStudio.kt): the Studio's own door to it. */
    private val inGame = p("Make it yours", "In game")

    /** The menu over a running game (MenuLookSettings.kt): on its own page in Settings too. */
    private val overGame = p("Menu look", "Menu look", "Menu colors", "Pip in the menu", "Menu rows")

    val spots: List<Spot> = listOf(
        Spot("topbar", R.string.studio_part_topbar, Glyph.Clock, p("Top bar", "Clock", "Battery") + hints + p("Top bar", "Stats and Quick buttons") + p("Dock", "System bar") + on("grid", "Dock", "Bar style") + p("Dock", "Bar buttons", "Bar icons"), mirrors = hints.toSet()),
        Spot(
            "tiles", R.string.studio_part_tiles, Glyph.Grid,
            p("Make it yours", "Home layout") +
                on("grid", "Icon grid", "Icon size", "One row", "Chosen icon", "Chosen icon size", "Icons beside it", "Row spacing", "Icon roundness", "Icon frame", "Space between icons", "Game counts", "Animated icons", "Scrolling", "Folders open") +
                on("orbit", "Orbit", "Orbit holds") + on("spotlight", "Spotlight", "Spotlight rail") + on("stage", "Stage", "Stage holds", "Stage cover size") +
                on("rows", "Layout", "Home rows", "System tiles") + on("other", "Layout", "Open folders") +
                p("System icons", "Icon art", "Tiles show", "Drawings show") + p("App icons", "Icon pack", "Fit other apps"),
        ),
        Spot(
            "games", R.string.studio_part_games, Glyph.Covers,
            p("Layout", "Games view", "Grid size", "Card shape", "Keep cover proportions", "Shelf look", "Systems open on", "Continue row"),
        ),
        Spot(
            "hero", R.string.studio_part_hero, Glyph.WideCard,
            on("grid", "Icon grid", "Row name", "Name position", "Row facts", "Above the icons", "Below the icons", "Row covers", "Art behind the row", "Hero split") + on("grid", "Extras", "Continue card", "Resume page") + on("grid", "Motion & home", "Recently played strip") +
                on("nogrid", "Layout", "Now playing") + on("orbit", "Orbit", "Continue ribbon"),
        ),
        Spot(
            "widgets", R.string.studio_part_widgets, Glyph.Widgets,
            p("Widgets", "Customize widgets", "Widgets on the home screen") + on("grid", "Widgets", "Widgets on the grid", "Move the widget row onto the grid"),
        ),
        Spot(
            "dock", R.string.studio_part_dock, Glyph.Dock,
            p("Dock", "Apps dock") + on("docked", "Dock", "Dock style") + on("docked", "Fine-tune", "Dock icon shape") + p("Fine-tune", "Dock icons") +
                on("docked", "Dock", "Dock on top") + on("docked", "Dock", "Auto-hide dock") +
                p("Home & play", "Choose dock apps") + on("grid", "Dock", "X and Y buttons"),
        ),
        Spot(
            "highlight", R.string.studio_part_highlight, Glyph.Highlight,
            p("Color & highlight", "Accent color", "Highlight style", "Surface") + p("Fine-tune", "Highlight thickness", "Focus zoom", "Card corners") +
                on("grid", "Motion", "Traveling highlight"),
        ),
        // Both screens' pictures, and what the other screen shows.
        Spot(
            "screens", R.string.studio_part_screens, Glyph.Image,
            p("Wallpaper", "Top screen", "Bottom screen", "Picture dimming") + on("spotlight", "Spotlight", "Spotlight backdrop") + on("stage", "Stage", "Stage backdrop") +
                on("grid", "Icon grid", "Color on the grid's screen", "Color on the other screen", "Beside one row") +
                otherScreen + inGame + overGame + p("Fine-tune", "Folder logo size", "Your screenshots"),
            mirrors = (otherScreen + overGame).toSet(),
        ),
        // What has no place of its own on the home: the lettering, how things move, what they sound like.
        Spot(
            "feel", R.string.studio_part_feel, Glyph.Motion,
            p("Make it yours", "Font") + on("nogrid", "Layout", "Game titles") + on("grid", "Motion & home", "Icon names") + p("Motion & home", "Floating titles") +
                p("Motion", "Animation style", "Reduce motion") + p("Fine-tune", "Wrap new games", "Unwrap all") + p("Motion & home", "Motion intensity") + on("grid", "Icon grid", "Swap animation") +
                on("spotlight", "Spotlight", "Spotlight motion") + sounds,
            mirrors = sounds.toSet(),
        ),
    )

    fun spot(id: String): Spot? = spots.firstOrNull { it.id == id }

    /** Rows that open a screen or do one thing when pressed: nothing is held, so nothing has to show. */
    val doors = setOf(
        "Customize widgets", "Move the widget row onto the grid", "Choose dock apps", "Bottom screen when idle", "In game", "Menu rows",
        "Share my look", "Get a look", "Manage theme packs", "Reset look",
    )

    /** Rows about movement: the picture of the option under the highlight plays it again and again. */
    val motion = setOf("Animation style", "Motion intensity", "Floating titles", "Swap animation")

    /** Rows that are heard, not seen. */
    val heard = setOf("Sound volume", "Music volume")

    /** Rows that change how things move: with Reduce motion on they change nothing, so they aren't offered. */
    val moving = motion + setOf("Spotlight motion", "Traveling highlight")

    /** Rows without a picture of their own: the home itself changes under them, on every layout that offers them. */
    val onHome = setOf(
        "System bar", "Bar buttons", "Bar icons", "X and Y buttons", "Home rows", "Orbit holds", "Spotlight rail", "Stage holds", "Stage cover size", "Continue ribbon",
        "Spotlight backdrop", "Stage backdrop", "Spotlight motion",
    )

    // --- What shows where ----------------------------------------------------------------------------------------

    /** Every home layout. */
    val layouts = listOf("grid", "shelves", "carousel", "list", "console", "orbit", "spotlight", "stage", "prism")

    /**
     * Where a row's effect is seen: on the home itself, in an open folder, on the other screen, on the pages of games
     * and the panels, on the grid's Resume page, on the Now playing card while a game is open, or nowhere.
     */
    enum class Place { Home, Folder, Other, Pages, Resume, Playing, Nowhere }

    /**
     * The home a row is asked about: its layout, and the settings that hide another row's effect. [picture]: a screen's
     * wallpaper is a picture or a video; [gridSpotlight]: the grid's other screen shows the Spotlight.
     */
    data class State(
        val layout: String, val systemBar: Boolean = true, /** Every icon of it is put away. */ val barEmpty: Boolean = false, val dock: Boolean = true, val dockMinimal: Boolean = false,
        /** The dock stands in the screen's edge: the grid has one at the top too. */
        val dockEdge: Boolean = false,
        /** And the dock is there: one bar that never hides, its icons as the bar's own, X beside the search it opens. */
        val edgeTop: Boolean = false,
        val picture: Boolean = true, val gridSpotlight: Boolean = true, /** It is one big picture, and the wallpaper is behind it. */ val gridPicture: Boolean = false, val still: Boolean = false,
        /** The grid home draws a clock and battery of its own, at the end of its caption strip. */
        val gridReadout: Boolean = GRID_READOUT,
        /** The games view this home's systems open in (Look.openView). */
        val view: String = "grid",
        /** A tile wears a GIF (AnimatedArt.anyTile): without one, when they play is nothing to choose. */
        val gifTiles: Boolean = true,
        /** The grid has one row of icons, and shows it its own way rather than Classic (OneRow.kt). */
        val oneRow: Boolean = false, val rowView: Boolean = false,
        /** The one-row view has its hints on the other screen ([rowHintsBelow]). */
        val rowHints: Boolean = false,
        /** The systems wear one of Tandem's sets, or on the icon grid its drawings (Look.artSet, tileArt, iconStyle). */
        val setWorn: Boolean = true, val tilesDrawn: Boolean = true,
        /** There is no other screen: what shows only there is nothing to choose ([ScreenRoles.oneScreen]). */
        val oneScreen: Boolean = false,
        /** Systems open in the folder panel, which wears the system's icon ([FolderOpen.POPUP]). */
        val folderPanel: Boolean = false,
        /** An installed pack draws its frames over game covers (PackParts.frames). */
        val packFrames: Boolean = false,
    )

    /** Whether this build's grid home has that readout ([State.gridReadout]): Clock and Battery show on the home there. */
    const val GRID_READOUT = true

    /** The homes with a dock of apps, the ones whose dock is the shared bar, and the ones whose bar can go on top. */
    private val docked = setOf("grid", "shelves", "carousel", "list", "console", "orbit", "stage")
    private val dockBar = setOf("grid", "carousel", "list", "console", "stage")
    /** The homes whose own cards never follow the theme's highlight: their highlight is drawn by the layout. */
    private val ownHighlight = setOf("orbit", "spotlight", "stage", "prism")

    /**
     * The one table of row by home: where the row [en] shows on the home [s], or null for a row the table doesn't
     * know (StudioPlanTest: there is none). The deck offers a row only where this isn't [Place.Nowhere].
     */
    fun place(en: String, s: State): Place? {
        val at = placed(en, s)
        // Widgets are arranged for this screen from there too.
        return if (s.oneScreen && at == Place.Other && en != "Customize widgets") Place.Nowhere else at
    }

    private fun placed(en: String, s: State): Place? {
        val l = s.layout
        fun home(on: Boolean) = if (on) Place.Home else Place.Nowhere
        fun only(vararg layouts: String, at: Place = Place.Home) = if (l in layouts) at else Place.Nowhere
        if (s.still && en in moving) return Place.Nowhere
        return when (en) {
            // The top bar.
            // Prism's home has neither, its pages have the bar with both.
            "Clock", "Battery" -> when { hasBar(l) || (l == "grid" && s.gridReadout) -> Place.Home; l == "prism" -> Place.Pages; l == "grid" && !s.gridSpotlight && !s.gridPicture -> Place.Nowhere; else -> Place.Other }
            "Stats and Quick buttons" -> home(hasBar(l) && !s.systemBar)
            "System bar" -> Place.Home
            "Bar buttons" -> home(s.systemBar && !s.barEmpty)
            "Bar icons" -> home(s.systemBar)
            "Bar style" -> if (s.systemBar && !s.barEmpty) only("grid") else Place.Nowhere
            "Button hints" -> Place.Home
            "Zoom hint" -> only("grid")
            "X and Y buttons" -> if (s.rowHints || s.edgeTop) Place.Nowhere else only("grid")
            // The layout and its icons.
            "Home layout", "Icon pack", "Fit other apps" -> Place.Home
            "Animated icons" -> if (s.gifTiles) only("grid") else Place.Nowhere
            // One row of icons: the presets, and with one of its own the parts of it, which stand in for the ordinary ones.
            "One row" -> if (s.oneRow) only("grid") else Place.Nowhere
            "Chosen icon", "Chosen icon size", "Icons beside it", "Row spacing", "Row name", "Name position", "Row facts", "Above the icons", "Below the icons", "Row covers", "Art behind the row", "Color on the grid's screen" -> if (s.rowView) only("grid") else Place.Nowhere
            "Color on the other screen" -> if (s.rowView && !s.gridPicture) only("grid", at = Place.Other) else Place.Nowhere
            "Beside one row" -> if (s.rowView && s.gridSpotlight) only("grid", at = Place.Other) else Place.Nowhere
            "Space between icons", "Icon names" -> if (s.rowView) Place.Nowhere else only("grid")
            "Icon size", "Icon roundness", "Icon frame", "Game counts", "Scrolling", "Hero split", "Recently played strip",
            "Traveling highlight", "Swap animation", "Widgets on the grid", "Move the widget row onto the grid" -> only("grid")
            "Folders open" -> only("grid", at = Place.Folder)
            "Other screen" -> only("grid", at = Place.Other)
            "Continue card", "Resume page" -> only("grid", at = Place.Resume)
            "Orbit holds", "Continue ribbon" -> only("orbit")
            "Spotlight rail", "Spotlight backdrop", "Spotlight motion" -> only("spotlight")
            "Stage holds", "Stage cover size", "Stage backdrop" -> only("stage")
            "Home rows" -> only("shelves", "console")
            "System tiles" -> only("shelves")
            // The Spotlight's rail is games and apps: no system's tile is on it.
            "Tiles show" -> only("grid")
            "Open folders" -> if (l == "grid" || l == "spotlight") Place.Nowhere else Place.Folder
            // These are homes of games: no system's icon is on them or on their pages. It is on the folder panel, when systems open
            // in it, and a pack may frame the covers (never those of the Spotlight's rail). The Console has it beside a system too,
            // on the other screen.
            "Icon art" -> when {
                l !in setOf("carousel", "list", "spotlight", "stage", "console") -> Place.Home
                s.folderPanel -> Place.Pages
                s.packFrames -> if (l == "spotlight") Place.Pages else Place.Home
                else -> only("console", at = Place.Other)
            }
            // Where a system's tile is: on the grid and beside a system on the other screen its drawing shows without a set too.
            // The Carousel, the Library, the Spotlight and the Stage, and the pages of games, have no tile of a system.
            "Drawings show" -> when (l) {
                "carousel", "list", "spotlight", "stage" -> Place.Nowhere
                "console" -> if (s.setWorn || s.tilesDrawn) Place.Other else Place.Nowhere
                "grid" -> home(s.setWorn || s.tilesDrawn)
                else -> Place.Home
            }
            // The pages of games.
            "Games view" -> Place.Pages
            // What only one games view has is offered while that is the view.
            "Grid size", "Card shape", "Keep cover proportions" -> if (s.view == "grid") Place.Pages else Place.Nowhere
            "Shelf look" -> if (s.view == "shelf" || s.view == "case") Place.Pages else Place.Nowhere
            // The Console's own: the tab a system opens on, and how many games its Continue tab holds.
            "Systems open on" -> only("console", at = Place.Pages)
            "Continue row" -> only("console")
            "Game titles" -> if (l == "grid" || s.view != "grid") Place.Nowhere else Place.Pages
            "Now playing" -> only("shelves", "carousel", "list", "console", at = Place.Playing)
            // Widgets.
            // Over a game, never on a home.
            "Menu look", "Menu colors", "Pip in the menu", "Menu rows" -> Place.Playing
            "Customize widgets", "Bottom screen when idle", "In game" -> Place.Other
            "Widgets on the home screen" -> only("grid", "shelves")
            // The dock.
            "Apps dock" -> home(l in docked)
            "Dock icons", "Choose dock apps" -> home(l in docked && s.dock)
            "Dock style" -> home(l in dockBar && s.dock)
            "Dock icon shape" -> home(l in dockBar && s.dock && !s.edgeTop)
            "Dock on top" -> home((l == "carousel" || l == "console" || l == "grid" && s.dockEdge) && s.dock)
            "Auto-hide dock" -> home(l in dockBar && l != "list" && s.dock && !s.edgeTop)
            // Colour and highlight: a home that draws its own highlight shows these on the pages of games.
            "Font" -> Place.Home
            // Orbit and Prism carry the accent on a few faint pixels, the Library's rows not at all (nor its thickness or zoom): a highlighted card on a system's page wears it whole.
            "Accent color" -> if (l == "orbit" || l == "prism" || l == "list") Place.Pages else Place.Home
            // Game art covers the wallpaper on these homes: it shows on a system's page.
            "Top screen" -> if (l == "carousel" || l == "console" || l == "spotlight" || l == "stage") Place.Pages else Place.Home
            "Highlight style" -> if (l in ownHighlight) Place.Pages else Place.Home
            // The grid's big cards hardly grow: a game's card on a system's page shows every step.
            "Wrap new games", "Unwrap all" -> Place.Pages
            "Focus zoom" -> if (l in ownHighlight || l == "grid" || l == "list") Place.Pages else Place.Home
            "Highlight thickness" -> if (l == "prism" || l == "list") Place.Pages else Place.Home
            "Card corners" -> when (l) { "grid", "list" -> Place.Nowhere; "orbit", "spotlight", "stage", "prism" -> Place.Pages; else -> Place.Home }
            "Surface" -> if (l == "grid" || l == "spotlight" || l == "prism") Place.Pages else Place.Home
            // The screens.
            "Bottom screen", "Folder logo size", "Your screenshots", "Floating titles" -> Place.Other
            "Style" -> if (l == "grid" || l == "spotlight") Place.Nowhere else Place.Other
            "Picture dimming" -> home(s.picture)
            // What is everywhere: how things move and sound, and the Share tab.
            "Animation style", "Reduce motion", "Motion intensity", "UI sounds", "Music", "Sound volume", "Music volume",
            "Share my look", "Get a look", "Manage theme packs", "Reset look" -> Place.Home
            else -> null
        }
    }

    /** Whether the deck offers the row [en] on the home [s]. */
    fun offers(en: String, s: State): Boolean = place(en, s) != Place.Nowhere

    /** Every row the home [s] offers, by label: the table's answer for the rows its layout's kind of home builds. */
    fun offered(s: State): List<String> {
        val kind = SettingsPlan.homeKind(s.layout)
        return (spots.flatMap { it.picks } + share).filter { SettingsPlan.shows(it.layout, kind) && offers(it.label, s) }.map { it.label }.distinct()
    }

    /** The parts with a row to show on the home [s], in the strip's order. */
    fun <T> live(parts: Map<String, List<T>>): List<Spot> = spots.filter { !parts[it.id].isNullOrEmpty() }.ifEmpty { spots }

    /** Whether a home of [layout] has the top bar with the clock and the battery (App.kt's topBarShowsStatus). */
    fun hasBar(layout: String): Boolean = layout != "grid" && layout != "prism"

    /** [moved]'s answer for a row that changes nothing on this home. */
    const val NOWHERE = ""

    /**
     * Where the row [en] goes on a home of [layout] when that isn't the part it is listed under: another part's id,
     * [NOWHERE] when it changes nothing there ([place]), null to stay. A home without the top bar shows the clock and
     * the battery on the other screen, so they are with that screen's rows.
     */
    fun moved(en: String, s: State): String? = when {
        !offers(en, s) -> NOWHERE
        en == "Clock" || en == "Battery" -> if (hasBar(s.layout) || (s.layout == "grid" && s.gridReadout)) null else "screens"
        else -> null
    }

    /** [parts] (rows by part) as the home [s] shows them: every row where it changes something to see, or nowhere. */
    fun <T> arrange(parts: Map<String, List<T>>, s: State, en: (T) -> String): Map<String, List<T>> {
        val out = LinkedHashMap<String, MutableList<T>>()
        val guests = LinkedHashMap<String, MutableList<T>>()
        for ((id, rows) in parts) {
            val kept = ArrayList<T>()
            for (r in rows) {
                // A tab's own rows (Fine-tune, Share) stay on it, or go.
                val to = moved(en(r), s).let { if (spot(id) == null && it != NOWHERE) null else it }
                when {
                    to == null -> kept += r
                    to != NOWHERE -> guests.getOrPut(to) { ArrayList() } += r
                }
            }
            out[id] = kept
        }
        // The rows that came from another part lead the one they went to.
        for ((id, rows) in guests) out[id] = (rows + out[id].orEmpty()).toMutableList()
        return out
    }

    /** What a part's board says on the home [s] when some of its rows are with another part there, and offered there. */
    @StringRes
    fun pointer(spot: String, s: State): Int? =
        when {
            spot == "topbar" && !hasBar(s.layout) && !(s.layout == "grid" && s.gridReadout) && (offers("Clock", s) || offers("Battery", s)) -> R.string.studio_topbar_elsewhere
            spot == "feel" && s.still -> R.string.studio_feel_still
            else -> null
        }

    /** The Fine-tune tab: the small dials, by label; each is a row of a part above, and a handle on it. */
    val tune: List<String> = listOf("Highlight thickness", "Focus zoom", "Card corners", "Dock icon shape", "Dock icons", "Folder logo size", "Wrap new games", "Your screenshots")

    /** The part a dial of [tune] is a handle on. */
    fun spotOf(label: String): Spot? = spots.firstOrNull { s -> s.picks.any { it.label == label && it !in s.mirrors } }

    /** The part the row [en] is on, on a home of [layout]: where search and "Customize this…" open the Studio. */
    fun partOf(en: String, s: State): String? {
        val listed = spots.firstOrNull { p -> p.picks.any { it.label == en && it !in p.mirrors } }?.id ?: spots.firstOrNull { p -> p.picks.any { it.label == en } }?.id
        return when (val to = moved(en, s)) { null -> listed; NOWHERE -> null; else -> to }
    }

    /**
     * What Y was pressed on: a system's, folder's or collection's tile, or a game; on the icon grid that game can stand on
     * its wide card, which is the Resume page while the game runs, or in the Recently played strip.
     */
    enum class On { Tile, Game, Card, Resume, Strip }

    /**
     * Where the looks of what Y was pressed [on] are changed: the part, and the row to stand on there when it isn't the
     * first. On the home [layout] ([onHome]) that is the row about it where the home has one, else the home's tiles,
     * never a row that shows only on the pages of games: the home would make way for one of those. On them, Games.
     */
    fun looksOf(layout: String, onHome: Boolean, on: On): Pair<String, String?> = when {
        !onHome -> "games" to null
        on == On.Tile -> START to null
        else -> when (layout) {
            "grid" -> when (on) {
                On.Card -> "hero" to "Continue card"
                On.Resume -> "hero" to "Resume page"
                On.Strip -> "hero" to "Recently played strip"
                else -> START to null
            }
            "shelves" -> START to "Home rows"
            "orbit" -> START to "Orbit holds"
            "spotlight" -> START to "Spotlight rail"
            "stage" -> START to "Stage cover size"
            "console" -> "games" to "Continue row"
            else -> START to null
        }
    }

    /** The Share tab: handing a look on, getting one, and starting over. */
    val share: List<SettingsPlan.Pick> = p("Share looks", "Share my look") + p("Make it yours", "Get a look", "Manage theme packs") + p("Extras", "Reset look")

    /** Every pick the Studio owns (not the mirrored ones): with SettingsPlan's, every row a feature builds. */
    val owned: List<SettingsPlan.Pick> get() = spots.flatMap { s -> s.picks.filter { it !in s.mirrors } } + share

    /** The part [by] places along the strip [among] from [from] (+1 towards its end), going round at the ends. */
    fun moveSpot(from: String, by: Int, among: List<Spot> = spots): String {
        val at = among.indexOfFirst { it.id == from }
        if (at < 0) return among.firstOrNull { it.id == START }?.id ?: among.firstOrNull()?.id ?: START
        return among[Math.floorMod(at + by, among.size)].id
    }

    /**
     * The row the D-pad moves to on a board of [n] rows, [COLUMNS] wide, from row [at]: along its line or down its
     * column, wrapping round both ways; on a last line that is short, a column it doesn't have goes to its last one.
     */
    fun moveKnob(at: Int, n: Int, dx: Int, dy: Int, columns: Int = COLUMNS): Int {
        if (n <= 0) return 0
        val lines = (n + columns - 1) / columns
        var line = at.coerceIn(0, n - 1) / columns
        var col = at.coerceIn(0, n - 1) % columns
        if (dx != 0) {
            val width = minOf(columns, n - line * columns)
            col = Math.floorMod(col + dx, width)
        }
        if (dy != 0) {
            line = Math.floorMod(line + dy, lines)
            col = minOf(col, n - line * columns - 1)
        }
        return line * columns + col
    }
}
