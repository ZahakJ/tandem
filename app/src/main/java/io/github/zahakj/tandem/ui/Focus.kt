package io.github.zahakj.tandem.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateListOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs

/*
 * How focus works everywhere in Tandem:
 *
 * 1. Every screen and popup has a route key and lists the keys of its focusable items in order.
 *    [rememberFocusTarget] picks the one that should hold focus: the remembered item if it still exists, otherwise
 *    its nearest surviving neighbour (an item was hidden, unfavorited, rescanned away), otherwise the first.
 * 2. Lazy lists and grids keep that item on screen with [KeepInView] (it scrolls only when the item isn't already
 *    fully visible, so returning to a grid doesn't jump), and remember their scroll position per route
 *    ([rememberRouteListState] / [rememberRouteGridState]).
 * 3. Items attach [takesFocus]: it records focus as it moves and asks for focus when its item is the target.
 *    Only the topmost layer may take focus: the screen when no popup is open, otherwise the newest popup
 *    ([Layers]). Popups trap the D-pad ([trapFocus]); the screen behind ignores navigation keys while one is open,
 *    and its items can't be focused at all then ([ScreenFocus]), so focus that falls out of a popup never lands
 *    on the screen behind and moves its highlight.
 */

/** The last highlighted item on each screen or popup, so coming back lands where you were. */
object FocusMemory {
    private val keys = HashMap<String, String>()
    private val orders = HashMap<String, List<String>>()
    /** The last item on each route that isn't [passing], to come back to once a passing item goes away. */
    private val steady = HashMap<String, String>()

    /**
     * Items that only show while a game runs (the icon grid's Resume page, the home list's Now playing card). Tandem
     * lands on them when it comes back, so their neighbour says nothing about where you were: once the game is
     * closed (or exits), focus goes back to the item highlighted before, like the system or folder it was started
     * from, instead of the neighbour (which was always the first tile).
     */
    private val passing = setOf(HomeExtras.RESUME, "now:resume", "now:more")

    fun remember(route: String, item: String) {
        if (promised?.let { it.route == route && it.item != item } == true) promised = null
        keys[route] = item
        if (route == Route.Home.key) onGridTile = item != HomeExtras.RESUME && item != "now" && !item.startsWith("recent:")
        if (item !in passing) steady[route] = item
    }
    fun get(route: String): String? = keys[route]

    /** The home's last item is, on the icon grid, a tile: not the wide card, Now playing or the Recently played strip. */
    var onGridTile by mutableStateOf(false)
        private set

    /** Forget a popup's last item, so it opens on its first row again. */
    fun forget(route: String) { keys.remove(route); if (route == Route.Home.key) onGridTile = false }

    /**
     * What each open popup's items recorded as they took focus (popup layer to route to item). A popup opened afresh
     * starts on its first row, or on what its opener put in memory just before (a picker's current value): only
     * what the popup itself recorded is forgotten as it closes ([closed]). While it stays open, going deeper and
     * coming back (a page of a Y menu, Back) still lands on the row you came from. Screens (no popup layer) and
     * kept screens remember as before: the library grid, Settings pages.
     */
    private val claims = java.util.IdentityHashMap<Any, HashMap<String, String>>()

    /** [item] on [route] took focus inside the popup [layer]. */
    fun claim(layer: Any, route: String, item: String) {
        claims.getOrPut(layer) { HashMap() }[route] = item
    }

    /** The popup [layer] closed: forget where its items were, unless something set it since. */
    fun closed(layer: Any) {
        val mine = claims.remove(layer) ?: return
        for ((route, item) in mine) if (keys[route] == item) { keys.remove(route); steady.remove(route) }
    }

    private class Promise(val route: String, val item: String, val at: Long, val who: Any?, val here: () -> Boolean)
    private var promised: Promise? = null

    /**
     * [item] on [route] is about to get the highlight, but isn't on the screen yet (a widget added pages away, a grid
     * that scrolls another way now). When the item that had it goes in the meantime, Android gives the focus to the
     * first thing it finds, and that counted as the one you moved to: the dock, a tile of the page before. So until
     * [item] has it no other item on [route] takes it ([mayTake]), or something is pressed ([pressed]). One that has it
     * needs none, unless it [goes] now and comes back. It counts only while the page that made it is [here]: every home
     * layout is the same route, and one put on in the grid's place got no highlight at all, for a tile that never came.
     */
    fun promise(route: String, item: String, goes: Boolean = false, now: Long = android.os.SystemClock.uptimeMillis(), here: () -> Boolean = { true }) {
        if (goes || holder(route) != item) promised = Promise(route, item, now, lastOn[route]?.takeIf { it.second == item }?.first, here)
    }

    /**
     * Puts the highlight back where it is now on the game [key], once that is there again (Undo after Hide): on each page
     * that remembers it, whatever its layout calls the item ("g:<key>").
     */
    fun backTo(key: String): () -> Unit {
        val at = keys.filterValues { it.endsWith(key) }
        return {
            for ((route, item) in at) remember(route, item)
            at.entries.let { all -> all.firstOrNull { it.key == Nav.route.key } ?: all.firstOrNull() }?.let { promise(it.key, it.value) }
        }
    }

    /** The item on [route] that has the highlight or is about to get it, known from the first frame of a start on. */
    fun due(route: String): String? = keys[route] ?: promised?.takeIf { it.route == route }?.item

    /** A direction or a finger (not A or B: they move no highlight): whatever it moves the highlight to is meant. */
    fun pressed() { promised = null }

    /** [item] on [route] may take the focus: it isn't [promise]d to another one, nor to the same app's other tile ([twinHad]) when [who] asks. */
    fun mayTake(route: String, item: String, now: Long = android.os.SystemClock.uptimeMillis(), who: Any? = null): Boolean =
        promised?.let { it.route != route || it.item == item && !(who != null && it.who != null && it.who !== who && twinHad(route, item, who)) || now - it.at > PROMISE_MS || !it.here() } ?: true

    /** Something that never comes doesn't keep the highlight from the rest for longer than this. */
    const val PROMISE_MS = 3000L

    /** The item holding focus on each route, with the [Nav.focusTick] it took it on (see [movedOn]). */
    private val holders = HashMap<String, Pair<String, Int>>()

    /** The item holding the focus on [route] right now, if any. */
    fun holder(route: String): String? = holders[route]?.first

    fun hold(route: String, item: String, has: Boolean) {
        if (has) { holders[route] = item to Nav.focusTick; if (promised?.route == route) promised = null }
        else if (holders[route]?.first == item) holders.remove(route)
    }

    /**
     * Another item on [route] took focus since focus was last handed back, so the target is stale: [item] scrolling
     * back into a lazy grid must not take focus from it (the highlight jumped back to the tile the folder opened on).
     */
    fun movedOn(route: String, item: String): Boolean =
        holders[route]?.let { (held, tick) -> held != item && tick == Nav.focusTick } == true

    /** [item] was among [route]'s items when its target was last worked out ([resolve]). */
    fun lists(route: String, item: String): Boolean = orders[route]?.contains(item) == true

    /** The item (its own token) the focus was on last, on each route, and how often such an item went away ([left]). */
    private val lastOn = HashMap<String, Pair<Any, String>>()
    private val lost = io.github.zahakj.tandem.data.mutableStateMapOf<String, Int>()

    fun lastOn(route: String, item: String, who: Any) { lastOn[route] = who to item }

    /** An app can have a tile on the grid and one in the dock, both by the name [item]: the highlight was on the other one, not on [who]. */
    fun twinHad(route: String, item: String, who: Any): Boolean = lastOn[route].let { it != null && it.second == item && it.first !== who }

    /**
     * The item [who] left the screen. When it was the one highlighted (a row that goes away once pressed: Remove,
     * Reset), the route's target has to take the focus now: it may well be the target it was before, in which case
     * nothing else asks it again and the highlight stayed where the row had been.
     */
    fun left(route: String, who: Any) {
        if (lastOn[route]?.first !== who) return
        lastOn.remove(route)
        lost[route] = (lost[route] ?: 0) + 1
    }

    /** Changes each time the highlighted item on [route] goes away (state). */
    fun lostOn(route: String): Int = lost[route] ?: 0

    /** See the notes at the top of this file. */
    fun resolve(route: String, items: List<String>): String? {
        val previous = orders[route]
        orders[route] = items
        if (items.isEmpty()) return null
        val wanted = keys[route] ?: return items.first()
        if (wanted in items) return wanted
        // Not one of these, but on the same page and not gone (the dock under Stage): it keeps its place.
        if (previous != null && wanted !in previous && PageFocus.stands(route, wanted)) return wanted
        val present = items.toHashSet()
        if (wanted in passing) steady[route]?.takeIf { it in present }?.let { keys[route] = it; return it }
        val at = previous?.indexOf(wanted) ?: -1
        val neighbour = if (at >= 0 && previous != null) {
            previous.subList(at + 1, previous.size).firstOrNull { it in present }
                ?: previous.subList(0, at).lastOrNull { it in present }
        } else null
        // One [promise]d is still to come: what stands in for it is not remembered in its place.
        val waits = promised?.let { it.route == route && it.item == wanted && android.os.SystemClock.uptimeMillis() - it.at <= PROMISE_MS } == true
        return (neighbour ?: items.first()).also { if (!waits) keys[route] = it }
    }
}

/**
 * The highlight is where the page or popup that shows has it: nothing that was closed still holds it. Read as a frame
 * begins, never while composing ([io.github.zahakj.tandem.BackAfter]).
 */
internal fun highlightLanded(): Boolean {
    Layers.top?.let { return Layers.holds(it) }
    if (Nav.overlayOpen || TopBarFocus.held) return true
    val route = Nav.route.key
    return FocusMemory.get(route).let { it == null || FocusMemory.holder(route) == it }
}

/** The item that should hold focus on [route]; recomputed when the items change or focus is handed back. */
@Composable
fun rememberFocusTarget(route: String, items: List<String>): String? {
    val layer = LocalLayer.current
    val tick = if (layer is KeptLayer) keptTick(layer) else Nav.focusTick
    return remember(route, items, tick) { FocusMemory.resolve(route, items) }
}

/**
 * [Nav.focusTick] for a screen kept composed while hidden (KeptScreen): it stands still while the screen is hidden,
 * so a resume or Home (each bumps the tick) doesn't recompose a hidden screen (Settings would rebuild every row).
 * Showing the screen bumps the tick, and this catches up then.
 */
@Composable
private fun keptTick(layer: KeptLayer): Int {
    val tick = remember(layer) { io.github.zahakj.tandem.data.mutableIntStateOf(Nav.focusTick) }
    LaunchedEffect(layer) {
        snapshotFlow { if (layer.dormant) -1 else Nav.focusTick }.collect { if (it >= 0) tick.intValue = it }
    }
    return tick.intValue
}

/** Open popups, oldest first. Only the newest may take focus; with none open, the screen may. */
object Layers {
    private val open = mutableStateListOf<Any>()
    /** The window (its root view) each popup is drawn in; null when it isn't known. */
    private val windows = java.util.IdentityHashMap<Any, android.view.View?>()
    /** Popups that hold the focus right now (read when a key arrives, so plain fields are enough). */
    private val holding = HashSet<Any>()
    val top: Any? get() = open.lastOrNull()
    /** How many popups are open (state: SoundCues whooshes when it goes up or down). */
    val count: Int get() = open.size
    fun push(id: Any, window: android.view.View? = null) { io.github.zahakj.tandem.Selection.opens(id); windows[id] = window; open.remove(id); open.add(id); handedBack = true }
    fun pop(id: Any) { if (open.remove(id)) handedBack = true; holding.remove(id); windows.remove(id) }

    /**
     * A popup came or went and nothing was pressed since (Idle.poke): the highlight comes along with it, or is back where
     * it was, at once, instead of growing after everything else has settled ([Motion.lit]).
     */
    @Volatile var handedBack = false

    /** The popup [id] is open (not closed, nor fading away). */
    fun isOpen(id: Any): Boolean = id in open

    /**
     * A popup is open over the screen drawn in [window] (one whose window isn't known covers every window). Reads
     * state, from where focus asks (focusProperties), so a popup opening or closing recomposes nothing.
     */
    fun covers(window: android.view.View): Boolean = ScreenFocus.covered(window, open.map { windows[it] })
    fun focusIn(id: Any, has: Boolean) { if (has) holding.add(id) else holding.remove(id) }

    /** The focus sits inside the popup [id]. */
    fun holds(id: Any): Boolean = id in holding

    /** True when the focus sits inside some popup (which may be drawn inside a screen, like the Systems panel). */
    val focusInPopup: Boolean get() = holding.isNotEmpty()
}

/**
 * Who may hold the focus when it moves on its own (pure, ScreenFocusTest): a screen's item only while no popup is open
 * over its window and its kept screen is showing. Windows are compared by identity: the top screen, the bottom screen
 * and the bottom-screen home each have their own, and a popup on one leaves the others free.
 */
object ScreenFocus {
    /** A popup is open over [window]: one in that window, or one whose window isn't known (null). */
    fun covered(window: Any, popupWindows: List<Any?>): Boolean = popupWindows.any { it == null || it === window }

    /** A screen's item may take the focus: its kept screen isn't [dormant] and no popup [covered] its window. */
    fun mayFocus(dormant: Boolean, covered: Boolean): Boolean = !dormant && !covered
}

/** The popup an item sits in; null for the screen. */
val LocalLayer = compositionLocalOf<Any?> { null }

/**
 * Everything on the screen (not in a popup or the top bar) that can take the focus right now, so the focus always has
 * somewhere to go back to: Down from the top bar, or the first D-pad press when nothing is highlighted. Items with a
 * key ([takesFocus]) say which screen and item they are; other cards join without one.
 */
object PageFocus {
    // Per window (its root view): the top and bottom screens each have their own focus.
    private class Entry(val root: android.view.View, val layer: Any?, val route: String?, val item: String?, val requester: FocusRequester) {
        /** On the screen being shown: a screen kept composed while hidden (Settings, after you leave it) doesn't count. */
        val shown: Boolean get() = layerActive(layer)
    }
    private val entries = java.util.IdentityHashMap<Any, Entry>()

    /** The first that fits. Under the lock, as every use of [entries]; the focus itself is asked for outside it. */
    private inline fun first(fits: (Entry) -> Boolean): Entry? = synchronized(entries) { entries.values.firstOrNull(fits) }

    fun add(token: Any, root: android.view.View, layer: Any?, route: String?, item: String?, requester: FocusRequester) { val e = Entry(root, layer, route, item, requester); synchronized(entries) { entries[token] = e } }

    /** [root]'s window has something on its page that takes the focus. */
    fun any(root: android.view.View): Boolean = first { it.root === root && it.shown } != null

    /** [requester] belongs to an item on the screen being shown. */
    fun shown(requester: FocusRequester): Boolean = first { it.requester === requester && it.shown } != null
    fun remove(token: Any) { synchronized(entries) { entries.remove(token) } }

    /** [item] on [route] is on screen now. */
    fun has(route: String, item: String): Boolean = first { it.route == route && it.item == item && it.shown } != null

    /** [item] is on [route]'s page, also while something is open over it; with [on], on that layer, also while its page is away. */
    fun stands(route: String, item: String, on: Any? = null): Boolean =
        first { it.route == route && it.item == item && if (on != null) it.layer === on else (it.layer as? KeptLayer)?.dormant != true } != null

    fun find(root: android.view.View, route: String, item: String?): FocusRequester? =
        item?.let { first { e -> e.root === root && e.shown && e.route == route && e.item == it }?.requester }

    /**
     * Gives [view], a window's whole content, the focus: on the item remembered for the page, so nothing moves. Asked
     * plainly, Android gives it to the first item there is, which then counts as the one you moved to.
     */
    fun give(view: android.view.View) {
        if (view.hasFocus()) return
        val route = Nav.route.key
        runCatching { find(view.rootView, route, FocusMemory.get(route))?.requestFocus() }
        if (!view.hasFocus()) view.requestFocus()
    }

    /** Waits a few frames for [view]'s window to have the item remembered for the page. */
    suspend fun awaitItem(view: android.view.View) {
        val route = Nav.route.key
        for (i in 0 until 12) {
            val item = FocusMemory.get(route) ?: return
            val there = find(view.rootView, route, item) != null
            androidx.compose.runtime.withFrameNanos { }
            if (there) return
        }
    }

    /** Moves the focus straight to [item] on [route], wherever it is on screen; false if it isn't there. */
    fun request(route: String, item: String): Boolean =
        first { it.shown && it.route == route && it.item == item }
            ?.let { runCatching { it.requester.requestFocus() }.isSuccess } ?: false

    /** Asks [requester] for the focus; true once [done] says it worked (checked after a frame). */
    suspend fun take(requester: FocusRequester, done: () -> Boolean): Boolean {
        runCatching { requester.requestFocus() }
        androidx.compose.runtime.withFrameNanos { }
        return done()
    }

    /** The first of [route]'s items, then any card on the screen, that takes the focus. */
    suspend fun takeAny(root: android.view.View, route: String, done: () -> Boolean): Boolean {
        val all = synchronized(entries) { entries.values.filter { it.root === root && it.shown } }
        for (e in all.filter { it.route == route } + all.filter { it.route != route }) if (take(e.requester, done)) return true
        return false
    }
}

/**
 * Only one screen shows a highlight: the one with the library. The other window's content can't take the focus at all,
 * so nothing lights up there, whoever gives it: Android (a new window's first card after a button press, the end of
 * touching), a tap on a card, or a key the library had no use for. Taps work there as ever.
 */
object OneHighlight {
    /** [content], a window's whole content, may have the highlight ([here]) or not; one it had goes. */
    fun set(content: android.view.ViewGroup, here: Boolean) {
        val want = if (here) android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS else android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
        if (content.descendantFocusability != want) content.descendantFocusability = want
        if (!here && content.hasFocus()) content.clearFocus()
    }

    /** The same from inside a window, as the library comes and goes. Before the content, which asks for the focus as it comes. */
    @Composable
    fun Rule(here: Boolean) {
        val content = androidx.compose.ui.platform.LocalView.current.parent as? android.view.ViewGroup ?: return
        DisposableEffect(content, here) {
            set(content, here)
            onDispose { }
        }
    }
}

/** True inside the top bar's buttons (Stats, Quick...), which are never where Down from the top bar goes back to. */
val LocalTopBar = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Who may put the focus in the top bar (pure, TopBarGateTest). When the highlighted item goes away (a system's world
 * replacing the Console, Find landing on a game in Stage), Compose clears the window's focus once the change is
 * applied; Android at once asks the window's root for the focus again, and Compose enters it at its first, topmost
 * focusable thing: the top bar's (the system bar's first button, or the running-games chip). That button then held
 * the focus on the screen's route in the same tick, so the screen's own item gave up taking it
 * ([FocusMemory.movedOn]) and the highlight stayed in the bar. So a
 * top-bar button may take the focus only from inside the bar ([held], Left and Right), on an Up press ([up]: Up
 * from the top of a page is the way in), or when asked for on purpose ([asked]); never on its own.
 */
object TopBarGate {
    fun mayFocus(held: Boolean, up: Boolean, asked: Boolean): Boolean = held || up || asked

    /**
     * Where the highlight goes back to after bar button [id] lost it ([TopBarFocus.returnTo], now [was]): to the
     * button when a popup opened over the page took it ([covered]: its Y menu, Start), so closing that popup lands
     * on the button and not on the game below; otherwise (Down, a tap on the page) as it was.
     */
    fun returnAfterLosing(id: String, covered: Boolean, was: String?): String? = if (covered) id else was
}

/**
 * The way back down from the top bar, on every screen and layout. Each layout hands focus back its own way (some
 * remember their item, some lie below the bar, some fill the screen beside it), and relying on any one of those
 * left Down doing nothing on some of them. So Down tries, until the focus has left the bar: the item last
 * highlighted on the screen ([noted] by every card and screen item), the screen's remembered item
 * ([Nav.focusTick]), whatever lies below, and at last the next thing in order. It can't stay in the bar.
 */
object TopBarFocus {
    /**
     * The top-bar buttons that hold the focus (one at most; kept so a move between two never reads as none). A set,
     * not a count: a button leaving the screen while highlighted (A opening its app) was let go twice, by its
     * disposal and its focus change, and the count fell below zero. Back on the home the button then took the focus
     * while "not held", its gate (mayFocus) shut behind it, and the focus fell to nothing: no ring, Left and Right dead.
     */
    private val holding = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())
    /** State, so the top bar's path (barCrumb) follows the highlight leaving the bar. */
    var holders by io.github.zahakj.tandem.data.mutableIntStateOf(0)
        private set
    /** [who] (any object of the button's own) holds the focus ([has]) or let it go; repeats change nothing. */
    fun hold(who: Any, has: Boolean) {
        if (if (has) holding.add(who) else holding.remove(who)) holders = holding.size
    }
    val held: Boolean get() = holders > 0
    /** The page items most recently highlighted, newest last: one may since have left the screen (a folder closed). */
    private val pages = ArrayDeque<java.lang.ref.WeakReference<FocusRequester>>()

    /** The top bar's buttons, left to right, while they are on screen. */
    private val chips = ArrayList<FocusRequester>()

    fun chip(requester: FocusRequester, on: Boolean) { if (on) chips += requester else chips.remove(requester) }

    /** True while an Up press is being handled (MainActivity): the one key that may move the focus up into the bar. */
    private var upKey = false
    /**
     * True while Left or Right goes along the bar. The button that is left lets go before the next one has the focus, and in
     * between nothing held it: asked just then, the next one's gate was shut and the highlight was on nothing.
     */
    private var alongKey = false
    fun along(view: android.view.View) { alongKey = true; view.post { alongKey = false } }
    /** Code asking a top-bar button for the focus on purpose ([ask]). */
    private var asks = 0
    /**
     * The bar button the highlight goes back to (SystemBar.kt): its app was opened from it, or a popup (its Y menu,
     * Start) opened over it. B back from that app, or that popup closing, lands on it again instead of the page.
     * State, so the button sees a popup close.
     */
    var returnTo by mutableStateOf<String?>(null)

    /** [returnTo] as the page now open was opened: that is for B back from it, nothing the page itself waits for. */
    private var openedFrom: String? = null
    fun opened() { openedFrom = returnTo }
    fun wentBack() { openedFrom = null }

    /** A page's item leaves the highlight to the bar button that is about to take it back. */
    val pageWaits: Boolean get() = returnTo != null && returnTo != openedFrom

    /** Runs [handle], an Up press, with the way into the bar open. */
    inline fun <T> byUp(handle: () -> T): T { up(true); try { return handle() } finally { up(false) } }
    fun up(on: Boolean) { upKey = on }

    /** Asks for the focus in the bar on purpose ([enter], a tap, B back from a bar app). */
    inline fun <T> ask(request: () -> T): T { asked(1); try { return request() } finally { asked(-1) } }
    fun asked(by: Int) { asks += by }

    /** A top-bar button may take the focus now (asked when focus moves, see [TopBarGate]). */
    fun mayFocus(): Boolean = TopBarGate.mayFocus(held || alongKey, upKey, asks > 0)

    /**
     * Into the top bar from a screen whose own Up never leads there (Spotlight's rail moves on Up, so its top is the
     * way in): the rightmost button, Quick, nearest the corner. False when there is no top bar (it steps aside while
     * trying layouts, for the try-on pill).
     */
    fun enter(): Boolean = if (LayoutSwitch.open) false else chips.lastOrNull()?.let { r -> ask { runCatching { r.requestFocus() }.isSuccess } } ?: false

    /** [requester]'s item on the screen (not in a popup or the top bar) took the focus. */
    fun noted(requester: FocusRequester) {
        pages.removeAll { it.get() == null || it.get() === requester }
        pages.addLast(java.lang.ref.WeakReference(requester))
        while (pages.size > 12) pages.removeFirst()
    }

    /** The press of Down that goes from the bar to the page. */
    internal val press = BarPress()

    suspend fun down(focus: androidx.compose.ui.focus.FocusManager, root: android.view.View) {
        val route = Nav.route.key
        // The screen's remembered item, when it is on screen.
        PageFocus.find(root, route, FocusMemory.get(route))?.let { if (PageFocus.take(it) { !held }) return }
        // The page items last highlighted, newest first; one that has left the screen simply doesn't take it.
        for (r in pages.toList().asReversed()) {
            val req = r.get() ?: continue
            if (!PageFocus.shown(req)) continue
            if (PageFocus.take(req) { !held }) return
        }
        Nav.focusTick++
        repeat(3) { androidx.compose.runtime.withFrameNanos { } }
        if (!held) return
        // Anything on the page at all: this screen's items first, then any card on the screen.
        if (PageFocus.takeAny(root, route) { !held }) return
        runCatching { focus.moveFocus(FocusDirection.Down) }
    }
}

/** Registers a popup layer while [visible]; content inside should be wrapped in [ProvideLayer]. */
@Composable
fun rememberLayer(visible: Boolean): Any {
    val id = remember { Any() }
    val view = androidx.compose.ui.platform.LocalView.current
    // Closing forgets where its rows were, so it opens afresh next time; its items record nothing while it fades.
    DisposableEffect(visible) {
        if (visible) Layers.push(id, view.rootView)
        onDispose { Layers.pop(id); if (visible) FocusMemory.closed(id) }
    }
    return id
}

@Composable
fun ProvideLayer(layer: Any, content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayer provides layer, content = content)

/**
 * True while the screen around it is on its way out (the route changed and its fade still runs). Focus handed back
 * on that change reached the leaving screen too, and its remembered row took the highlight back from the screen
 * being shown (Back from a Settings page landed on Search). Reads state: call it in a snapshotFlow.
 */
val LocalScreenLeaving = staticCompositionLocalOf<() -> Boolean> { { false } }

/**
 * The layer of a screen kept composed while hidden (KeptScreen in App.kt). Its items may take focus only while
 * [dormant] is false. A state, not a different layer value, so showing or hiding the screen recomposes nothing.
 * One inside another ([parent]: a home layout composed ahead inside the kept home, LayoutWarm) is dormant while either is.
 */
class KeptLayer(private val parent: KeptLayer? = null, private val route: Route? = null) {
    private var own by mutableStateOf(true)
    var dormant: Boolean
        get() = own || parent?.dormant == true
        set(value) { own = value }

    /** Its page isn't the one open, known in the very frame that changes: [dormant] follows once that is composed. */
    val away: Boolean get() = dormant || route != null && route != shownRoute()
}

/**
 * [lit], and still so while its screen goes, is away, and comes back until the highlight has been handed back: what an item
 * says only while it is highlighted leaves and returns with its page.
 */
@Composable
internal fun litWithPage(lit: Boolean): Boolean {
    val layer = LocalLayer.current as? KeptLayer
    val was = remember { booleanArrayOf(lit) }
    val back = remember { mutableStateOf(false) }
    // Only the one that had it asks for the page.
    val away = (lit || was[0]) && layer?.dormant == true
    if (lit) was[0] = true else if (!away && !back.value) was[0] = false
    LaunchedEffect(lit, away) {
        if (away) back.value = true
        else if (back.value) { if (!lit) kotlinx.coroutines.delay(HANDED_BACK_MS); back.value = false }
    }
    return was[0]
}

/** By then the page coming back has its highlight; without it, the highlight went somewhere else. */
internal const val HANDED_BACK_MS = 300L

/** True when items in [layer] may take focus. Reads state: call it in composition or in a snapshotFlow. */
fun layerActive(layer: Any?): Boolean = when (layer) {
    null -> Layers.top == null && !Nav.overlayOpen
    is KeptLayer -> !layer.dormant && Layers.top == null && !Nav.overlayOpen
    else -> Layers.top == layer
}

/** True when items in the current layer may take focus. */
@Composable
fun layerActive(): Boolean = layerActive(LocalLayer.current)

/**
 * Hooks an item into focus handling: remembers it on [routeKey] when it gets focus, and takes focus when [wanted]
 * (it is the target from [rememberFocusTarget]) and its layer is on top; while [asks] is false it never does.
 *
 * Whether the layer is on top is watched inside the effect, not read while composing: a popup opening or closing
 * (or a kept screen showing) would otherwise recompose every focusable item on the screen underneath.
 */
@Composable
fun Modifier.takesFocus(routeKey: String, itemKey: String, wanted: Boolean, asks: () -> Boolean = { true }): Modifier {
    val layer = LocalLayer.current
    val kept = layer is KeptLayer
    val popup = layer != null && !kept
    return takesFocusWhen(routeKey, itemKey, wanted) {
        // A screen kept composed while hidden (the Settings tiles) is shown again before it recomposes with its new
        // target, so [wanted] is still the one from its last hand back: the Search bar or the first tile took the
        // focus and the tile of the page just left gave up. The item remembered since (Nav.back notes that tile)
        // decides, while it is on screen. A popup's row too: handed back a focus that had fallen behind it, the row
        // it opened on took it before the list was composed with the row you had moved to.
        val now = FocusMemory.get(routeKey)?.takeIf { kept && PageFocus.has(routeKey, it) || popup && FocusMemory.lists(routeKey, it) }?.let { it == itemKey } ?: wanted
        if (now && asks()) Want.Yes else Want.No
    }
}

/** Whether an item should take the focus handed back. */
private enum class Want { Yes, No }

/**
 * [takesFocus], asking [wanted] each time focus is handed back rather than once when the item was composed. Items
 * aren't composed again when you leave a screen and come back, so a choice made then went stale: on the Carousel
 * home the card highlighted when Tandem started took the focus back after every folder you opened and left.
 */
@Composable
private fun Modifier.takesFocusWhen(routeKey: String, itemKey: String, key: Any?, wanted: () -> Want): Modifier {
    val requester = remember { FocusRequester() }
    val focused = remember { booleanArrayOf(false) }
    val layer = LocalLayer.current
    val view = androidx.compose.ui.platform.LocalView.current
    val leaving = LocalScreenLeaving.current
    val left = LocalPaneLeaving.current
    // On the screen's list of things that can take the focus, while it is on screen.
    val onPage = layer == null || layer is KeptLayer
    DisposableEffect(routeKey, itemKey, onPage) {
        val token = Any()
        if (onPage) PageFocus.add(token, view.rootView, layer, routeKey, itemKey, requester)
        onDispose { PageFocus.remove(token) }
    }
    val place by rememberUpdatedState(routeKey to itemKey)
    // Counted in FocusCards while it holds the focus, so a window left without a highlight is noticed (rescue).
    DisposableEffect(view) {
        onDispose {
            if (focused[0]) { FocusCards.held(view.rootView, focused, false); FocusMemory.hold(place.first, place.second, false) }
            FocusMemory.left(place.first, focused)
        }
    }
    LaunchedEffect(routeKey, key, layer) {
        // Focus handed back (Nav.focusTick: a resume, Home) asks again. Watched here rather than read while composing,
        // so a resume doesn't recompose every focusable item on the screen in its first frame.
        var lost = FocusMemory.lostOn(routeKey)
        var tried = -1
        snapshotFlow { Triple(Nav.focusTick, layerActive(layer) && !leaving(), FocusMemory.lostOn(routeKey)) }.collectLatest { (tick, active, gone) ->
            val fell = gone != lost && tried == tick
            lost = gone
            if (!active || wanted() == Want.No) return@collectLatest
            // Asked only because the highlighted item went away: not when the focus is somewhere else by now (the
            // top bar, the popup's header).
            if (fell) {
                androidx.compose.runtime.withFrameNanos { }
                if (if (onPage) FocusCards.holds(view.rootView) else Layers.holds(layer!!)) return@collectLatest
            }
            tried = tick
            var waited = false
            // The item may still be animating in or not laid out yet; keep asking briefly until it takes focus.
            // The first try comes right after the next frame (the item is laid out by then), so a screen's highlight
            // shows at once instead of 70 ms late.
            repeat(12) { i ->
                if (i == 0) androidx.compose.runtime.withFrameNanos { } else delay(70)
                if (focused[0] || FocusMemory.movedOn(routeKey, itemKey)) return@collectLatest
                // Its twin has it: asking on, the two took it from each other, and a press between them was lost.
                if (FocusMemory.holder(routeKey) == itemKey) return@collectLatest
                if (i == 0 && FocusMemory.twinHad(routeKey, itemKey, focused)) return@repeat
                // B back from an app opened from the system bar: its button takes the highlight back (SystemBar.kt),
                // so the page waits for it rather than flash its own first: on the home for as long as the button
                // tries (it hands the focus back here, Nav.focusTick, if it never gets it), elsewhere a moment.
                if (onPage && TopBarFocus.pageWaits && (i < 5 || Nav.route == Route.Home)) { waited = true; return@repeat }
                // It has it: done waiting, not this item's turn.
                if (waited && TopBarFocus.held) return@collectLatest
                when (wanted()) {
                    Want.No -> return@collectLatest
                    Want.Yes -> runCatching { requester.requestFocus() }
                }
            }
        }
    }
    // A screen's item never takes the focus while a popup is open over its window (or while its kept screen is
    // hidden), however the focus gets there. When the popup's highlighted row went away (B from a page of the game's
    // edit screen) the focus fell back to the window, which handed it to the first card it found: the first game in
    // the Console's row behind, whose onFocus then moved the home's highlight to it. Asked when focus moves, not
    // while composing, so a popup opening recomposes nothing.
    val guard = if (onPage) Modifier.focusProperties {
        canFocus = ScreenFocus.mayFocus((layer as? KeptLayer)?.dormant == true, Layers.covers(view.rootView)) && FocusMemory.mayTake(routeKey, itemKey, who = focused)
    } else Modifier.focusProperties { if (!focused[0] && left()) canFocus = false }
    return this.then(guard).focusRequester(requester).onFocusChanged {
        if (focused[0] != it.isFocused) FocusCards.held(view.rootView, focused, it.isFocused)
        focused[0] = it.isFocused
        FocusMemory.hold(routeKey, itemKey, it.isFocused)
        // A popup fading away records nothing: what it holds was forgotten as it closed.
        val live = onPage || Layers.isOpen(layer!!)
        if (it.isFocused) FocusMemory.lastOn(routeKey, itemKey, focused)
        if (it.isFocused && live) FocusMemory.remember(routeKey, itemKey)
        if (it.isFocused && !onPage && live) FocusMemory.claim(layer!!, routeKey, itemKey)
        if (it.isFocused && (layer == null || layer is KeptLayer)) TopBarFocus.noted(requester)
    }
}

/**
 * Older form: takes focus when it was the last highlighted item on [routeKey], or when nothing was remembered and
 * [fallback] is true; something remembered that isn't [known] on this screen counts as nothing, and while [asks] is
 * false none of them wants it. Prefer [rememberFocusTarget] + [takesFocus], which also copes with the item disappearing.
 */
@Composable
fun Modifier.remembersFocus(routeKey: String, itemKey: String, fallback: Boolean, known: (String) -> Boolean = { true }, asks: () -> Boolean = { true }): Modifier {
    // Asked when focus is handed back: the remembered item may have changed since this was composed.
    return takesFocusWhen(routeKey, itemKey, fallback) {
        if (asks() && (FocusMemory.get(routeKey)?.takeIf { it == itemKey || known(it) }?.let { it == itemKey } ?: fallback)) Want.Yes else Want.No
    }
}

/** Scroll positions per route, so a list comes back exactly where it was. */
object ScrollMemory {
    private val positions = HashMap<String, Pair<Int, Int>>()
    fun get(key: String): Pair<Int, Int>? = positions[key]
    fun put(key: String, index: Int, offset: Int) { positions[key] = index to offset }
}

@Composable
fun rememberRouteListState(key: String): LazyListState {
    val state = remember(key) { ScrollMemory.get(key).let { LazyListState(it?.first ?: 0, it?.second ?: 0) } }
    DisposableEffect(state) { onDispose { ScrollMemory.put(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) } }
    return state
}

@Composable
fun rememberRouteGridState(key: String): LazyGridState {
    val state = remember(key) { ScrollMemory.get(key).let { gridState(it?.first ?: 0, it?.second ?: 0) } }
    DisposableEffect(state) { onDispose { ScrollMemory.put(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) } }
    return state
}

private suspend fun LazyListState.keepVisible(index: Int, room: Float) {
    fun bounds() = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.let { it.offset to it.offset + it.size }
    show(index, room, ::bounds, layoutInfo.viewportStartOffset, layoutInfo.viewportEndOffset) { scrollToItem(index) }
}

private suspend fun LazyGridState.keepVisible(index: Int, room: Float) {
    fun bounds() = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.let { it.offset.y to it.offset.y + it.size.height }
    show(index, room, ::bounds, layoutInfo.viewportStartOffset, layoutInfo.viewportEndOffset) { scrollToItem(index) }
}

/**
 * Shows item [index] whole, moving the list as little as it can: an item that already shows whole stays put, one
 * partly off an edge comes in [room] clear of that edge, and one not laid out yet is scrolled to first and backed
 * off [room] from the top. scrollBy stops at either end, so an item near the end never jumps to the top and back.
 * [start] and [end] are the list's viewport, in the same coordinates as [bounds].
 */
private suspend fun androidx.compose.foundation.gestures.ScrollableState.show(
    index: Int, room: Float, bounds: () -> Pair<Int, Int>?, start: Int, end: Int, jump: suspend () -> Unit,
) {
    val keep = if (index > 0) room else 0f
    val seen = bounds()
    if (seen == null) {
        jump()
        val top = bounds()?.first ?: return
        if (top < keep) scrollBy(top - keep)
        return
    }
    val (top, bottom) = seen
    if (top >= start && bottom <= end) return
    scrollBy(if (top < start || bottom - top > end - start) top - keep else bottom - end + room)
}

/**
 * Keeps item [index] (the focus target) on screen: when a screen opens, when focus is handed back, and when the
 * target moves (after sorting, or a played game jumping to the front). Lazy lists only compose what's on screen,
 * so an item scrolled away can't take focus until it is scrolled to. [snap]: a list whose items snap to its top
 * (the home rows) puts the item at the top whenever it isn't wholly in view, instead of moving the least it can;
 * [before]: with this many items ahead of it.
 */
@Composable
fun KeepInView(state: LazyListState, index: Int, room: Dp = KeepRoom, snap: Boolean = false, before: Int = 0) {
    val roomPx = with(LocalDensity.current) { room.toPx() }
    LaunchedEffect(state, index, Nav.focusTick) {
        if (index < 0) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > index }
        runCatching {
            if (!snap) state.keepVisible(index, roomPx)
            else if (state.layoutInfo.visibleItemsInfo.none { it.index == index && it.offset >= state.layoutInfo.viewportStartOffset && it.offset + it.size <= state.layoutInfo.viewportEndOffset }) {
                state.scrollToItem((index - before).coerceAtLeast(0))
                if (index > 0 && roomPx > 0f) state.scrollBy(-roomPx)
            }
        }
    }
}

@Composable
fun KeepInView(state: LazyGridState, index: Int, room: Dp = KeepRoom) {
    val roomPx = with(LocalDensity.current) { room.toPx() }
    LaunchedEffect(state, index, Nav.focusTick) {
        if (index < 0) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > index }
        runCatching { state.keepVisible(index, roomPx) }
    }
}

/** How far [KeepInView] keeps a scrolled-to item from the top edge (past the edge fade, see Edges.kt). */
val KeepRoom = 28.dp

/**
 * Scrolling that keeps [pad] of room around the highlighted item, so a card that grows when highlighted (and its
 * glow) is never cut off at the edge of a list, and a row's heading stays in sight.
 */
@OptIn(ExperimentalFoundationApi::class)
internal open class PaddedBringIntoView(private val pad: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val room = minOf(pad, ((containerSize - size) / 2f).coerceAtLeast(0f))
        val lead = offset - room
        val trail = offset + size + room - containerSize
        return when {
            lead < 0f -> lead
            trail > 0f -> minOf(trail, lead)
            else -> 0f
        }
    }
}

/**
 * [PaddedBringIntoView] for one list that knows how far [state] can still scroll, and never asks for more. Compose
 * stops a bring-into-view scroll the moment the list can't take all of a frame's step, and drops every request
 * waiting on it: asking for room the list doesn't have (more than its end padding) would end each scroll near the
 * top or bottom with a jolt, and could leave the row it was for short of the edge.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class ListBringIntoView(pad: Float, val state: LazyListState) : PaddedBringIntoView(pad) {
    // Stiffer than the default spring (1500), so a held D-pad's highlight, which this one scroll follows (see
    // lazyDpad), stays in view at the held D-pad's full speed; a single step still glides, in about 0.1 s.
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = androidx.compose.animation.core.spring(stiffness = 4000f)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val d = super.calculateScrollDistance(offset, size, containerSize)
        val info = state.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull() ?: return d
        val last = info.visibleItemsInfo.last()
        // Every item shows whole already: only the padding under the last one is left to scroll, and it shows nothing.
        if (d > 0f && first.index == 0 && first.offset >= 0 && state.showsLastWhole()) return 0f
        return when {
            d < 0f && first.index == 0 -> maxOf(d, first.offset.toFloat().coerceAtMost(0f))
            d > 0f && last.index == info.totalItemsCount - 1 ->
                minOf(d, (last.offset + last.size - info.viewportEndOffset + info.afterContentPadding).toFloat().coerceAtLeast(0f))
            else -> d
        }
    }
}

/**
 * Focus scrolling for a sideways list [state] of equal cards [step] apart (a card and the gap after it), [whole] of
 * them showing whole beside a part of the next: it always comes to rest with a whole card at its start, [side] in,
 * never with a neighbour cut there. Only the list's end can still cut one, where the last card stands at the end.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class WholeCardsBringIntoView(private val side: Float, private val step: Float, private val whole: Int, private val state: LazyListState, private val rtl: Boolean) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // From the list's own start: right to left, that is the right edge, and scrolling on goes left.
        val at = if (rtl) containerSize - offset - size else offset
        val d = when {
            at < side - 1f -> at - side
            at + size > containerSize - side + 1f -> at - side - (whole - 1) * step
            else -> return 0f
        }
        val info = state.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull() ?: return 0f
        val last = info.visibleItemsInfo.last()
        // Never more than the list can really scroll (see ListBringIntoView).
        val can = when {
            d < 0f && first.index == 0 -> maxOf(d, first.offset.toFloat().coerceAtMost(0f))
            d > 0f && last.index == info.totalItemsCount - 1 -> minOf(d, (last.offset + last.size - info.viewportEndOffset + info.afterContentPadding).toFloat().coerceAtLeast(0f))
            else -> d
        }
        return if (rtl) -can else can
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WholeCardScrolling(state: LazyListState, side: Dp, step: Dp, whole: Int, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val rtl = isRtl
    val spec = remember(state, side, step, whole, density, rtl) { with(density) { WholeCardsBringIntoView(side.toPx(), step.toPx(), whole, state, rtl) } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** The last item is on screen, all of it. What can still scroll then is the padding under it. */
internal fun LazyListState.showsLastWhole(): Boolean {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return false
    return last.index == info.totalItemsCount - 1 && last.offset + last.size <= info.viewportEndOffset
}

/** For a list that scrolls itself in another way (the home rows snap to each row). */
@OptIn(ExperimentalFoundationApi::class)
private object NoBringIntoView : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PaddedScrolling(pad: Dp = 40.dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { pad.toPx() }
    val spec = remember(px) { PaddedBringIntoView(px) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * Focus scrolling for the one list [state] inside [content] (put nothing else that scrolls in it, or give that its
 * own [PaddedScrolling]): [pad] of room around the highlighted row, within what the list can really scroll. A long
 * list of rows passes a [pad] taller than a row, so the row after the highlighted one already shows whole and a
 * held D-pad glides down rows that are in view before they are highlighted.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListScrolling(state: LazyListState, pad: Dp = 40.dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { pad.toPx() }
    val spec = remember(px, state) { ListBringIntoView(px, state) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * A list item whose highlighted child brings the whole item into view, from its top (a section heading above the
 * row, a gallery's title), and [extra] above that (the list's top padding, so the first item shows the very top),
 * in the same scroll as the child. A second scroll for the heading, started after the first, fought it: while the
 * D-pad was held it cancelled the scroll to the next row and pulled the list back up to a heading left behind.
 * With [whole], down to its bottom too (the chips and names under a row's covers). Where the heading and the child
 * don't fit together in [room] (the height that shows, in px), the child comes in alone.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.showsFromTop(extra: Dp = 0.dp, whole: Boolean = false, room: (() -> Int)? = null): Modifier {
    val px = with(LocalDensity.current) { extra.toPx() }
    val height = remember { floatArrayOf(0f) }
    val responder = remember(px, whole) {
        object : androidx.compose.foundation.relocation.BringIntoViewResponder {
            override fun calculateRectForParent(localRect: androidx.compose.ui.geometry.Rect) =
                if (room != null && localRect.bottom + px > room()) localRect
                else localRect.copy(top = minOf(localRect.top, 0f) - px, bottom = if (whole) maxOf(localRect.bottom, height[0]) else localRect.bottom)

            // The item doesn't scroll; the list it sits in does.
            override suspend fun bringChildIntoView(localRect: () -> androidx.compose.ui.geometry.Rect?) = Unit
        }
    }
    return (if (whole) onSizeChanged { height[0] = it.height.toFloat() } else this).bringIntoViewResponder(responder)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoAutoScrolling(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBringIntoViewSpec provides NoBringIntoView, content = content)

/**
 * Keeps D-pad focus inside a popup instead of wandering to the screen underneath. Focus asked for in code (another
 * popup opening on top, or the screen once this one closes) still moves.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.trapFocus(): Modifier =
    focusProperties { exit = { d -> if (d == FocusDirection.Enter) FocusRequester.Default else FocusRequester.Cancel } }.focusGroup()

/** D-pad and select keys: the ones the screen behind an open popup must ignore. */
fun KeyEvent.isNavKey(): Boolean = when (key) {
    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.DirectionCenter,
    Key.Enter, Key.NumPadEnter, Key.ButtonA, Key.Tab, Key.PageUp, Key.PageDown, Key.MoveHome, Key.MoveEnd -> true
    else -> false
}

/**
 * While [enabled], [handler] sees controller buttons before anything else (see [Buttons.intercept]); with [front],
 * before every handler without it, even ones added later (a mode over screens that come and go under it).
 */
@Composable
fun InterceptButtons(enabled: Boolean, front: Boolean = false, handler: (Button) -> Boolean) {
    val current by rememberUpdatedState(handler)
    // A home layout composed ahead (LayoutWarm) sees no buttons until it is put on.
    val asleep = LocalSlotAsleep.current
    val owner = androidx.compose.ui.platform.LocalContext.current.let { it as? io.github.zahakj.tandem.MainActivity ?: (it as? android.content.ContextWrapper)?.baseContext as? io.github.zahakj.tandem.MainActivity }
    DisposableEffect(enabled, front) {
        val remove = if (enabled) Buttons.intercept({ !asleep() && current(it) }, owner, front) else null
        onDispose { remove?.invoke() }
    }
}

/** The last non-null [value], for popups that keep showing their content while they animate away. */
@Composable
fun <T : Any> rememberLatest(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return holder[0] as T?
}

/*
 * Horizontal rows. Left and Right move along a row and stop at its ends: they never jump out to another row, the
 * side panel or the top bar. Up and Down leave the row as usual. With a [RowFocus], coming back into the row (Up
 * or Down from the rows around it) lands on the item last highlighted there instead of whichever is nearest.
 */

/**
 * Which focusable things (FocusCards, and every item with [takesFocus], so icon-grid tiles too) hold the focus right
 * now, per window (main thread only). Per window, because Tandem has several (the top screen, the bottom screen, the
 * bottom-screen home): a card highlighted in one of them says nothing about the other, and one global count kept the
 * top screen from ever getting its highlight back.
 */
object FocusCards {
    /** Each holder, with the root view of its window when it took the focus (a detached view's root is itself). */
    private val holders = java.util.IdentityHashMap<Any, android.view.View>()

    /** [who] in the window whose root view is [root] gained ([has]) or lost the focus. */
    fun held(root: android.view.View, who: Any, has: Boolean) {
        if (has) holders[who] = root else holders.remove(who)
    }

    /** Something in [root]'s window holds the focus. */
    fun holds(root: android.view.View): Boolean = holders.values.any { it === root }

    /**
     * Called on every D-pad press, and when the library's window gets the focus back. When nothing in [root]'s window
     * (null: unknown) holds the focus (touch navigation took it away, the focused card went away, Tandem came back
     * without a highlight), the screen's or popup's remembered item takes it again, so the press always shows one.
     * A card behind an open popup doesn't count: it can't be moved from (the page ignores the D-pad then), so with the
     * focus fallen there every press did nothing.
     */
    fun rescue(root: android.view.View?) {
        if (root != null && holds(root) && (Layers.focusInPopup || !Layers.covers(root))) return
        Nav.focusTick++
    }
}

/** Remembers the last highlighted item of one row. Items join with [rowItem]; the row uses [focusRow]. */
class RowFocus {
    private val requesters = HashMap<String, FocusRequester>()
    internal var last: String? = null
    internal fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    internal fun gone(key: String) { requesters.remove(key); if (last == key) last = null }
    internal val lastRequester: FocusRequester? get() = last?.let { requesters[it] }
}

@Composable
fun rememberRowFocus(): RowFocus = remember { RowFocus() }

/** Makes this container a row: Left/Right stop at its ends; entering it returns to [memory]'s last item, with [upDown] only by Up or Down. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.focusRow(memory: RowFocus? = null, upDown: Boolean = false): Modifier = focusProperties {
    exit = { d -> if (d == FocusDirection.Left || d == FocusDirection.Right) RowEnd.stop(d) else FocusRequester.Default }
    if (memory != null) enter = { d -> memory.lastRequester?.takeIf { !upDown || d == FocusDirection.Up || d == FocusDirection.Down } ?: FocusRequester.Default }
}.focusGroup()

/** An item of a row with a [RowFocus]: recorded when highlighted, so the row can come back to it. */
@Composable
fun Modifier.rowItem(memory: RowFocus, key: String): Modifier {
    val requester = remember(memory, key) { memory.requester(key) }
    DisposableEffect(memory, key) { onDispose { memory.gone(key) } }
    return focusRequester(requester).onFocusChanged { if (it.isFocused) memory.last = key }
}

/**
 * The area screens are drawn in (below the top bar). Left and Right can't leave it, so the top bar is never
 * reached sideways from a screen.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.screenContent(): Modifier = focusProperties {
    exit = { d -> if (d == FocusDirection.Left || d == FocusDirection.Right) RowEnd.stop(d) else FocusRequester.Default }
}.focusGroup()

/**
 * The top bar: Down goes back to the screen's highlighted item (not to whatever sits under the button), and
 * Left/Right/Up stop at its ends.
 *
 * Down is handled as a key, not left to focus search: the bar lies over the screens, so the screens' focus group
 * starts at the very top of the window, under the bar, and is never "below" a button in it. Focus search found
 * nothing at all, the exit below never ran, and Down from Stats or Quick did nothing (only B got you back).
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.topBarFocus(): Modifier = onKeyEvent { e ->
    if (e.key != Key.DirectionDown) return@onKeyEvent false
    if (e.type == KeyEventType.KeyDown) Nav.focusTick++
    true
}.focusProperties {
    exit = { d ->
        when (d) {
            FocusDirection.Enter -> FocusRequester.Default
            FocusDirection.Down -> { Nav.focusTick++; FocusRequester.Cancel }
            else -> FocusRequester.Cancel
        }
    }
}.focusGroup()

/**
 * The buttons in a popup's header (sort and view, over a folder's games). Items join with [headerControl]; the row
 * that holds them uses [headerFocus].
 *
 * Up from the content lands on the button lined up with the item it leaves, not on whichever button's centre is
 * nearest: focus search goes by centres, so the wide sort button beat the small view button sitting right above
 * the last column. Lined up means by the nearer edge: an item in the right half of the screen goes to the button
 * whose right edge is closest to its own, one in the left half by left edges. Down goes back to the content's
 * highlighted item (the one Up came from), like the top bar.
 */
class HeaderFocus {
    internal class Control {
        val requester = FocusRequester()
        var coords: LayoutCoordinates? = null
    }

    private val controls = HashMap<String, Control>()
    internal fun control(key: String) = controls.getOrPut(key) { Control() }
    internal fun gone(key: String) { controls.remove(key) }

    /** The button Up from the highlighted item should land on (the item's place comes from [liftOrigin]). */
    internal fun above(): FocusRequester {
        val from = ActionMenu.origin?.takeIf { it.isAttached } ?: return FocusRequester.Default
        val src = from.boundsInWindow()
        val right = src.center.x > from.findRootCoordinates().size.width / 2f
        val best = controls.values.mapNotNull { c -> c.coords?.takeIf { it.isAttached }?.let { c to it.boundsInWindow() } }
            .minByOrNull { (_, r) -> if (right) abs(r.right - src.right) else abs(r.left - src.left) }
        return best?.first?.requester ?: FocusRequester.Default
    }
}

@Composable
fun rememberHeaderFocus(): HeaderFocus = remember { HeaderFocus() }

/** The row of header buttons: Up from the content enters at the button above, Down goes back to the content. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.headerFocus(header: HeaderFocus): Modifier = onKeyEvent { e ->
    // A key, as in the top bar: focus search would pick the item nearest the button, not the one Up came from.
    if (e.key != Key.DirectionDown) return@onKeyEvent false
    if (e.type == KeyEventType.KeyDown) Nav.focusTick++
    true
}.focusProperties {
    enter = { d -> if (d == FocusDirection.Up) header.above() else FocusRequester.Default }
    exit = { d -> if (d == FocusDirection.Enter) FocusRequester.Default else FocusRequester.Cancel }
}.focusGroup()

/** A button in a [headerFocus] row. Its place is a field write per layout; nothing recomposes. */
@Composable
fun Modifier.headerControl(header: HeaderFocus, key: String): Modifier {
    val control = remember(header, key) { header.control(key) }
    DisposableEffect(header, key) { onDispose { header.gone(key) } }
    return focusRequester(control.requester).onGloballyPositioned { control.coords = it }
}
