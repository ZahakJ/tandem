package io.github.zahakj.tandem.data

/** Where one of Tandem's own apps stands. [Start] is no place of its own: every one of them is in Start anyway. */
enum class OwnPlace { Bar, Home, Dock, Start }

/**
 * Where Tandem's own apps stand (the Plaza, the Journal, Settings...): the top bar, the home, the dock, or only
 * in Start. Each has one place to begin with ([BAR], [HOME], else Start), and moving it ([move]) takes it from where it
 * was, so nothing shows twice unless the player adds a second one by hand. Every home reads its apps here.
 *
 * It is kept where it always was: the bar in the look ([Look.barIcons]), the dock in the home's settings, the home's
 * tiles in the icon grid's arrangement. Plain Kotlin (OwnPlacesTest); ui/OwnApps.kt reads and writes the stores.
 */
object OwnPlaces {
    /** In the bar from the start, in its order. */
    val BAR = listOf("plaza", "achievements", "journal", "gallery", "settings")

    /** On the home from the start: where a game is picked. */
    val HOME = listOf("upnext", "shop")

    /** Every one of them, in the order Start has them. */
    val ALL = BAR.dropLast(1) + HOME + listOf("settings", "music", "files", "notes", "pad", "themes", "handbook", "system")

    /** The bar's icons of Tandem before 0.18, which [Look.barHidden] is about. */
    private val OLD_BAR = listOf("shop", "plaza", "stats", "achievements", "journal", "gallery", "upnext", "settings")

    /** As many as the bar holds beside the clock on the narrowest screen. */
    const val BAR_MOST = 8

    private const val PREFIX = "tandem:"

    fun key(id: String): String = PREFIX + id

    /** A tile's app, whichever way it was put on the home: as its own tile, or as an app from the dock's menu. */
    fun idOf(tile: String): String? = tile.removePrefix("app:").takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)

    data class State(
        /** The bar is on. */
        val barOn: Boolean = true,
        /** The player's own bar ([Look.barIcons]); null: Tandem's. */
        val icons: List<String>? = null,
        /** Put away before the bar could be chosen ([Look.barHidden]). */
        val barHidden: List<String> = emptyList(),
        /** How the bar stood where the home's apps are its guests ([Look.barLine]): their places among its own icons. */
        val line: List<String> = emptyList(),
        /** The apps in the dock, as it holds them. */
        val dock: List<String> = emptyList(),
        /** This home shows the dock. */
        val dockOn: Boolean = true,
        val added: List<String> = emptyList(),
        val hidden: List<String> = emptyList(),
        val order: List<String> = emptyList(),
        /** A PC is connected: without one there is no Shop outside Start. */
        val shop: Boolean = false,
    ) {
        /** The bar as it is kept: with those the dock has for now. */
        val bar: List<String> get() = icons?.filter { it in ALL }?.distinct() ?: BAR.filter { it !in barHidden }

        fun there(id: String): Boolean = id != "shop" || shop

        fun docked(id: String): Boolean = dockOn && key(id) in dock

        /** Put on the home by hand. */
        fun byHand(id: String): Boolean = key(id) in added || "app:" + key(id) in added
    }

    /** On the home unless taken off it: [HOME], and with the bar switched off what would be in it. */
    fun homeDefaults(s: State): List<String> =
        (HOME + if (s.barOn) emptyList() else s.bar - "settings").distinct()
            .filter { (!s.barOn || it !in s.bar) && s.there(it) && !s.docked(it) && "app:" + key(it) !in s.added }

    /** The apps on the home, in the order of its tiles. */
    fun home(s: State): List<String> {
        val defaults = homeDefaults(s).filter { key(it) !in s.hidden }
        // One put there by hand shows even if this list has never heard of it.
        val on = (ALL + s.added.mapNotNull(::idOf)).distinct().filter { it in defaults || s.byHand(it) }
        fun at(id: String) = s.order.indexOfFirst { idOf(it) == id }.let { if (it < 0) Int.MAX_VALUE else it }
        return on.sortedBy(::at)
    }

    /**
     * The bar's icons. One the dock shows isn't there too. A home with no room for apps ([spots] false: the Library is
     * one long list of games) has its apps here instead of losing them: behind the bar's own, or where [State.line] has them.
     */
    fun bar(s: State, spots: Boolean = true): List<String> {
        if (!s.barOn) return emptyList()
        val own = s.bar.filter { s.there(it) && !s.docked(it) }.take(BAR_MOST)
        if (spots) return own
        val guests = home(s).filter { it !in own && s.there(it) && !s.docked(it) }.take(BAR_MOST - own.size)
        // The bar's own keep the order they have on every home; the line only says where the guests stand among them.
        val next = own.iterator()
        val placed = s.line.distinct().mapNotNull { if (it in guests) it else if (it in own && next.hasNext()) next.next() else null }
        return (placed + own + guests).distinct()
    }

    /** Every place [id] shows in. More than one only when the player added it twice. */
    fun places(s: State, id: String, spots: Boolean = true): Set<OwnPlace> = buildSet {
        if (id in bar(s, spots)) add(OwnPlace.Bar)
        if (spots && id in home(s)) add(OwnPlace.Home)
        if (s.docked(id)) add(OwnPlace.Dock)
        if (isEmpty()) add(OwnPlace.Start)
    }

    /** The places this home has. */
    fun offered(s: State, spots: Boolean = true): List<OwnPlace> =
        listOfNotNull(OwnPlace.Bar.takeIf { s.barOn }, OwnPlace.Home.takeIf { spots }, OwnPlace.Dock.takeIf { s.dockOn }, OwnPlace.Start)

    /** Whether [id] can go to the bar: it is there, or there is room. */
    fun roomInBar(s: State, id: String, spots: Boolean = true): Boolean = bar(s, spots).let { id in it || it.size < BAR_MOST }

    /**
     * The bar holds [shown] in that order. What it has but doesn't show now (the dock has it, no PC) stays behind them. The
     * home's apps are only its guests where the home has no room for them ([bar]): they stay the home's, and their places among the icons are kept beside it ([State.line]).
     */
    fun arrange(s: State, shown: List<String>, spots: Boolean = true): State {
        val was = bar(s, spots)
        val icons = shown.filter { it in s.bar || spots || it !in home(s) } + s.bar.filter { it !in shown && it !in was }
        return s.copy(icons = if (icons == s.bar) s.icons else icons, line = if (spots) s.line else shown)
    }

    /** [id] stands in [to] and nowhere else: last in the bar or the dock, in the first free spot after the home's tiles. */
    fun move(s: State, id: String, to: OwnPlace): State {
        val k = key(id)
        val tiles = setOf(k, "app:$k")
        val off = s.copy(
            icons = s.bar - id, dock = s.dock - k, added = s.added.filter { it !in tiles },
            hidden = if (k in s.hidden) s.hidden else s.hidden + k,
            order = GridSlots.trim(s.order.map { if (it in tiles) GridSlots.EMPTY else it }),
        )
        return when (to) {
            OwnPlace.Bar -> off.copy(icons = off.bar + id)
            OwnPlace.Dock -> off.copy(dock = off.dock + k)
            OwnPlace.Home -> off.copy(added = off.added + k, hidden = off.hidden - k)
            OwnPlace.Start -> off
        }
    }

    /** [id] one icon along the bar as it shows; the same state at its ends. */
    fun along(s: State, id: String, by: Int, spots: Boolean = true): State {
        val shown = bar(s, spots)
        val to = shown.getOrNull(shown.indexOf(id).also { if (it < 0) return s } + by) ?: return s
        if (!spots) return arrange(s, shown.map { if (it == id) to else if (it == to) id else it }, spots = false)
        val all = s.bar.toMutableList()
        val (a, b) = all.indexOf(id) to all.indexOf(to)
        if (a < 0 || b < 0) return s
        all.add(b, all.removeAt(a))
        return s.copy(icons = all)
    }

    /** [id] changes places with the own app [by] before or after it among the home's tiles; the rest stay where they are. */
    fun alongHome(s: State, id: String, by: Int): State {
        val shown = home(s)
        val to = shown.getOrNull(shown.indexOf(id).also { if (it < 0) return s } + by) ?: return s
        val order = s.order.toMutableList()
        fun at(x: String): Int = order.indexOfFirst { idOf(it) == x }
        // One the arrangement doesn't have yet stands after it, in the order they show.
        for (x in shown) if (at(x) < 0) order += if (key(x) in s.added || !s.byHand(x)) key(x) else "app:" + key(x)
        val (a, b) = at(id) to at(to)
        order[a] = order[b].also { order[b] = order[a] }
        return s.copy(order = order)
    }

    /** Taken off the bar by the player, and not in the dock: a tile an import gave it is its one place outside Start. */
    fun takenOff(s: State, id: String): Boolean = id in BAR && id !in s.bar && !s.docked(id)

    /** What [Look.barHidden] says of a bar chosen here, for a Tandem that knows only that. */
    fun oldHidden(icons: List<String>): List<String> = OLD_BAR.filter { OwnIds.now(it) !in icons }

    /** An arrangement from before each app had one place is brought over once ([tidy]). 1 is 0.17.1's, whose import twins are gone already; before 3 Stats was an app of its own ([OwnIds]). */
    const val VERSION = 3

    /**
     * The home of a Tandem before 0.18, each app in one place, everything else in its order. [imported]: the tiles the
     * import from another frontend put there, by its own record. Those were never put there by hand, and stood in the
     * bar or the dock as well: they go, and their slots close up. Any other tile stays, twice or not, and so does one
     * whose icon the player took off the bar.
     */
    fun tidy(c: IconGridConfig, s: State, imported: Set<String>): IconGridConfig {
        if (c.own >= 2) return c.copy(own = VERSION)
        val inFolders = c.folders.flatMap { it.items }.toSet()
        val twins = if (c.own >= 1) emptySet() else c.added.filter { it in imported && it.startsWith(PREFIX) && it !in inFolders && !takenOff(s, it.removePrefix(PREFIX)) }.toSet()
        if (!s.barOn) {
            // Without the bar all of them were tiles, the tools too: these stay. What is one anyway needs no import's word
            // for it, or it would stay on beside the bar once that is on.
            val anyway = homeDefaults(s).map(::key).toSet()
            val tools = listOf("notes", "themes", "files", "pad").map(::key).filter { it !in c.hidden && it !in c.added }
            return c.copy(own = VERSION, added = c.added - (twins intersect anyway) + tools)
        }
        // Play next and the Shop come from the bar: on the home now, unless they were put away there.
        val away = HOME.filter { it in s.barHidden && !s.byHand(it) }.map(::key)
        return c.copy(
            own = VERSION, added = c.added - twins, order = BarTiles.closeUp(c.order, twins),
            hidden = c.hidden - HOME.map(::key).toSet() + away,
        )
    }
}
