package io.github.zahakj.tandem

import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** Something a group tile stands for, so Y can open a menu for it. */
sealed interface GroupTarget {
    data class System(val platformId: String, val folder: String? = null) : GroupTarget
    data class Collection(val id: String) : GroupTarget
    data object Genres : GroupTarget
}

/** What is highlighted on the top screen; the bottom screen shows details for it. */
sealed interface Selected {
    data object Home : Selected
    data class System(val library: PlatformLibrary) : Selected
    /** A subfolder, genre or other collection of games. [target] is what Y opens a menu for. */
    data class Group(val title: String, val subtitle: String, val games: List<Game>, val color: Color, val target: GroupTarget? = null) : Selected
    data class GameItem(val game: Game) : Selected
    /** An app in the dock: an Android package, one of Tandem's own ("tandem:settings"), or All apps (Dock.ALL_APPS). */
    data class App(val pkg: String) : Selected
    /** A row on the settings screen, so the bottom screen can explain it. */
    data class Setting(val title: String, val value: String, val detail: String?, val color: Color, val action: String = Tx.s(R.string.menus_selected_change)) : Selected
    /** A button of the system bar (ui/SystemBar.kt), by its built-in app's id: the bottom screen shows its preview. */
    data class Bar(val id: String) : Selected
}

/** The page's selection once [now] is highlighted: a system bar button leaves it as it was (SelectionPageTest). */
fun pageSelection(page: Selected, now: Selected): Selected = if (now is Selected.Bar) page else now

object Selection {
    private var state by mutableStateOf<Selected>(Selected.Home)

    /** When [current] was last set (uptime ms), so a screen can tell whether anything on it took focus. */
    var setAt = 0L
        private set

    /** What the page under the top bar has highlighted: [current], kept through a visit to the system bar. */
    private var pageState by mutableStateOf<Selected>(Selected.Home)

    /**
     * What a panel about one thing is about (a game's saves), while it is open: the other screen shows that and nothing
     * else, whatever the page beneath highlights meanwhile. The page's own highlight is there again as the panel closes.
     */
    var about by mutableStateOf<Selected?>(null)

    var current: Selected
        get() = about ?: state
        set(value) {
            if (value != returned) returned = null
            // Something else took the highlight before the one waiting for its frame was said: that one is past.
            if (late != null && waiting === late) { waiting = null; late = null }
            passing = null
            caught = false
            state = value; pageState = pageSelection(pageState, value); setAt = SystemClock.uptimeMillis(); said = saying; unsaid = false; popupUnsaid = false
        }

    /**
     * The page now open has highlighted nothing yet: [current] is what the page before it had. The other screen keeps
     * that while the old page leaves, and never brings it back with the new one (ui/BottomScreen.kt).
     */
    var unsaid by mutableStateOf(false)
        private set

    /**
     * The page that shows is left (Nav), before what it had is kept: what still waited for the highlight to rest is said
     * now, as its own last word, and never over the page that opens. The first item highlighted there, or here again when
     * it is turned round at once, is no quick step after the last one.
     */
    fun pageLeaves() { runWaiting(); stepped = -QUICK_MS }

    /** Another page opens (Nav). */
    fun pageOpens() { unsaid = true; returned = null; leaveBeneath() }

    /** An item of the page took the highlight. One that says nothing of its own stands for the page: [Selected.Home]. */
    fun answered() { if (unsaid && waiting == null) current = Selected.Home }

    /** The page has highlighted nothing for a while: what the page before it had is let go, for the buttons too. */
    fun letGo() { state = Selected.Home; pageState = Selected.Home; said = null }

    /** The highlighted card's own words for [current], and the ones being said right now ([by]). */
    private var said: (() -> Unit)? = null
    private var saying: (() -> Unit)? = null

    /** Runs [say], a card's answer to being highlighted; whatever it selects, it can be asked to say [again]. */
    fun by(say: () -> Unit) {
        val before = saying
        saying = say
        try { say() } finally { saying = before }
    }

    /** The card is gone: it has nothing more to say. */
    fun gone(say: () -> Unit) { if (said === say) said = null }

    /**
     * The language changed: the highlighted item's words were made in the one before, so its card says them again. One
     * that wasn't highlighted by a card (a layout's own stage) gets its words from what it stands for.
     */
    fun again() {
        val now = state
        if (now !is Selected.Group && now !is Selected.Setting) return
        val say = said
        if (say != null) { by(say); return }
        val id = ((now as? Selected.Group)?.target as? GroupTarget.Collection)?.id ?: return
        val title = Collections.byId(id)?.title ?: return
        current = (now as Selected.Group).copy(title = title, subtitle = Tx.p(R.plurals.home_games_count, now.games.size))
    }

    /**
     * What the screen's own highlight is on, for what lies behind it (the hero wallpaper, the wallpaper's tint): a
     * system bar button highlighted above the page doesn't take the background over, so it stays the game's.
     */
    val page: Selected get() = pageState

    /** Both, as they are now, to [restore] when the home shows again after a screen opened from it (Nav). */
    fun keep(): Kept = Kept(state, pageState)

    fun restore(kept: Kept) { state = kept.current; pageState = kept.page; setAt = SystemClock.uptimeMillis(); said = saying; unsaid = false; popupUnsaid = false }

    class Kept(val current: Selected, val page: Selected)

    /** What was highlighted before the first of the popups now over the page opened, and those popups. */
    private var beneath: Kept? = null
    private val over = HashSet<String>()
    private var returned by mutableStateOf<Selected?>(null)

    /** The popup that just opened has highlighted nothing yet: [current] is still the page's, and so are the buttons said with it. */
    var popupUnsaid by mutableStateOf(false)
        private set
    /** One with nothing to highlight (an empty folder) speaks for itself after this long (ms). */
    private const val SILENT_MS = 600L
    private val silent = Runnable { popupUnsaid = false }

    /**
     * A popup that highlights things of its own ([who]: search, a folder) opened over the page, or closed. As the last
     * one closes the page has what it had again in that very frame, not when its item has the focus back: the other
     * screen changes with this one.
     */
    fun popup(who: String, open: Boolean) {
        if (open && !held) runWaiting()
        if (open) gone = null
        if (open) { if (over.isEmpty()) { beneath = keep(); popupUnsaid = true; main.removeCallbacks(silent); main.postDelayed(silent, SILENT_MS) }; over += who; return }
        if (!over.remove(who) || over.isNotEmpty()) return
        val was = beneath ?: return
        beneath = null
        waiting = null
        passing = null
        main.removeCallbacks(flush)
        gone = io.github.zahakj.tandem.ui.Layers.top
        returned = was.current.takeIf { it != state }
        restore(was)
    }

    /**
     * The popup that closed last ([popup]). Closed while it was still opening, its first item takes the highlight only now:
     * the page has its own back already, and that item's name stood there over it.
     */
    private var gone: Any? = null

    /** Something in the popup [layer] has the highlight: whether it still has a say. */
    fun hears(layer: Any?): Boolean = layer == null || layer !== gone

    /** The popup [layer] is open (again). */
    fun opens(layer: Any) { if (gone === layer) gone = null }

    /** What the popup over the page closes for is elsewhere (a game starts, another page opens): nothing is put back. */
    fun leaveBeneath() { beneath = null; popupUnsaid = false }

    /**
     * A popup closed and the page has its highlight back: shown again as it was, with no entrance. Until something else
     * is highlighted, not for a time: the frame a popup closes in can be a long one. Asked as things appear, never followed.
     */
    val returning: Boolean get() = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { backWithPage }

    /** The same, followed: the details are the page's own in the frame the popup goes. */
    val backWithPage: Boolean get() = returned.let { it != null && it == state }

    /** While the D-pad is held, the details catch up once the highlight has rested this long (ms). */
    const val SETTLE_MS = 150L

    /** Steps closer together than this (ms) are a run, whether the D-pad is held or tapped. */
    const val QUICK_MS = 160L
    /** Closer than this (ms) it is one press said twice, not a second one. */
    private const val SAME_MS = 30L
    private var stepped = -QUICK_MS
    private var run = false

    /** True while a D-pad direction is held down (key repeats arriving). */
    var held by mutableStateOf(false)
        private set
    /** What the highlight passes while the D-pad is held: its name and its small picture, both at hand already. */
    class Passing(val title: String, val kind: String, val art: io.github.zahakj.tandem.ui.TileArt?, val color: Color)

    /** The item under the highlight while the details wait for it to rest; null when [current] is it. */
    var passing by mutableStateOf<Passing?>(null)
        private set

    /** [current] just caught up with the one [passing]: its details stand in for that, with no way out and in of their own. */
    var caught by mutableStateOf(false)
        private set

    private var waiting: (() -> Unit)? = null
    /** [waiting], when it waits for the next frame only ([follow] with later). */
    private var late: (() -> Unit)? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val flush = Runnable { runWaiting() }

    /**
     * Shows what a newly highlighted item is ([update] sets [current] and anything that goes with it). At once,
     * except while the D-pad is held: the highlight still moves on every repeat, but the details it drives (the
     * other screen's Spotlight, the name by Pip, a hero wallpaper) wait until the highlight rests ([SETTLE_MS], or
     * the D-pad is let go) and then show the item it stopped on, instead of starting a transition for every item
     * passed on the way (each one is a crossfade, a new picture and a logo popping in, on both screens' main thread).
     * [pass] says what to show of each item meanwhile ([passing]).
     * [later]: a single press too lets the highlight have its frame alone, and the details start on the next one; presses
     * following each other within [QUICK_MS] pass by as a held D-pad does.
     */
    fun follow(later: Boolean = false, pass: (() -> Passing)? = null, update: () -> Unit) {
        caught = false
        val say = saying
        val now = SystemClock.uptimeMillis()
        val gap = now - stepped
        if (gap !in 0 until SAME_MS) run = gap in SAME_MS until QUICK_MS
        stepped = now
        val passes = held || later && run
        if (!held && !later) {
            main.removeCallbacks(flush)
            waiting = null
            passing = null
            update()
            return
        }
        waiting = { if (say == null) update() else { saying = say; try { update() } finally { saying = null } } }
        main.removeCallbacks(flush)
        // Not held, nothing it waited for comes back over what is highlighted meanwhile.
        if (passes) { if (!held) late = waiting; if (pass != null) passing = pass(); main.postDelayed(flush, SETTLE_MS) } else nextFrame()
    }

    /** As [follow] with later, for what has nothing to show in passing: with the D-pad held its details come at once. */
    fun followNext(update: () -> Unit) {
        if (!held) { follow(later = true, update = update); return }
        // What the highlight passed on its way here is past, and never takes this one's place once it rests.
        main.removeCallbacks(flush)
        waiting = null
        update()
    }

    /** Runs what waits once a frame with the highlight in it has been drawn: the first callback can still be that frame's own. */
    private fun nextFrame() {
        val soon = waiting
        late = soon
        val frames = android.view.Choreographer.getInstance()
        frames.postFrameCallback { frames.postFrameCallback { if (soon != null && soon === waiting) runWaiting() } }
    }

    /** The D-pad is held down (key repeats arrive), or was let go: then the details catch up at once. */
    fun holding(on: Boolean) {
        if (held == on) return
        held = on
        if (!on) runWaiting()
    }

    private fun runWaiting() {
        main.removeCallbacks(flush)
        val w = waiting ?: return
        waiting = null
        val card = passing != null
        passing = null
        w()
        caught = card
    }
}

/**
 * Logical controller buttons, named after the button each command sits on by default: a screen that checks
 * `b == Button.Y` means "the options button", whatever Options is bound to (Bindings.kt). A and B are handled as
 * select and back. The last four are commands with no button of their own until the user gives them one; a
 * screen handles them only where they make sense.
 */
enum class Button {
    X, Y, Start, Select, L1, R1, L2, R2, SidePanel, Favourite, Screenshot, Clip,

    /** The highlighted game's whole story (StoryReader), wherever a story is shown clipped. */
    Story,

    /** Search (the left stick's click unless rebound), where a screen has games to search. */
    Search,

    /** Options held on the icon grid: pick the highlighted tile up (Command.Grab). */
    Grab;

    /** The command this button stands for when pressed on its own (a tapped hint, a direct [Buttons.press]). */
    val command: Command get() = when (this) {
        X -> Command.Action
        Y -> Command.Options
        Start -> Command.StartMenu
        Select -> Command.Surprise
        L1 -> Command.Previous
        R1 -> Command.Next
        L2 -> Command.PageUp
        R2 -> Command.PageDown
        SidePanel -> Command.SidePanel
        Favourite -> Command.Favourite
        Screenshot -> Command.Screenshot
        Clip -> Command.Clip
        Story -> Command.Story
        Search -> Command.Search
        Grab -> Command.Grab
    }
}

/** The Tandem screen the user is looking at; any other (a stale copy in another task) ignores buttons. */
object ActiveHost {
    @Volatile var token: Any? = null
}

object Buttons {
    private val presses = MutableSharedFlow<Button>(extraBufferCapacity = 8)

    /**
     * Every press, for the screens' collectors. While the library is drawn on the bottom screen behind another app
     * ([LibraryGuest]), only collectors in that composition get them (told apart by their composition's frame
     * clock): the stopped top library keeps its collectors and would act on the same press.
     */
    val events: Flow<Button> = flow {
        val clock = currentCoroutineContext()[MonotonicFrameClock]
        presses.collect { if (LibraryGuest.accepts(clock)) emit(it) }
    }
    private val handlers = ArrayList<(Button) -> Boolean>()
    /** Handlers that go before every one in [handlers], however late those were added ([intercept]'s front). */
    private val fronts = ArrayList<(Button) -> Boolean>()

    /**
     * Popups that own some buttons (the keyboard's X and Start, for example) register here. The newest handler
     * sees a press first; when it returns true the press stops there and never reaches [events], so the screen
     * underneath can't act on the same press.
     *
     * A mode over screens that change while it lasts (Start › Layout's try-on: each layout put on adds its own
     * handlers, newer than the mode's) registers with [front]: front handlers see every press before the others,
     * whenever those were added.
     */
    fun intercept(handler: (Button) -> Boolean, owner: Any? = null, front: Boolean = false): () -> Unit {
        val h: (Button) -> Boolean = { b -> (owner == null || owner === ActiveHost.token) && handler(b) }
        val list = if (front) fronts else handlers
        list += h
        return { list -= h }
    }

    /**
     * The commands behind the press being handled right now (Bindings.kt). Usually just the button's own; two
     * commands that share a button (Page down and Side panel on R2) arrive as one press that carries both, and a
     * screen asks [has] to tell which of them its button means here.
     */
    var commands: Set<Command> = emptySet()
        private set

    /** Whether the press being handled means [c]. Only meaningful inside a handler or collector. */
    fun has(c: Command): Boolean = c in commands

    /**
     * The press being handled is a held shoulder repeating (ChordEngine.REPEATS), not a press of its own. A screen
     * where a repeat would do harm (a zoom that lays the whole grid out again, a switch that flips back) ignores it.
     */
    var repeat: Boolean = false
        private set

    /** Called on the main thread for every press. [commands] are the commands this press means, see [has]. */
    fun press(b: Button, commands: Set<Command> = setOf(b.command), repeat: Boolean = false) {
        // Collectors run a little later, on the main dispatcher, so the set stays until the next press.
        this.commands = commands
        this.repeat = repeat
        for (h in fronts.asReversed() + handlers.asReversed()) if (h(b)) return
        presses.tryEmit(b)
    }
}

/** The scanned library, shared by all screens. */
object Libraries {
    var all by mutableStateOf<List<PlatformLibrary>?>(null)

    fun of(game: Game): PlatformLibrary? = all?.firstOrNull { it.platform.id == game.platform.id }
    fun byId(id: String): PlatformLibrary? = all?.firstOrNull { it.platform.id == id }
    /** Every game of every system. Built once per scan, not on every call. */
    val games: List<Game>
        get() {
            val libs = all
            val cached = gamesCache
            if (cached != null && cached.first === libs) return cached.second
            return libs.orEmpty().flatMap { it.games }.also { gamesCache = libs to it }
        }

    @Volatile private var gamesCache: Pair<List<PlatformLibrary>?, List<Game>>? = null

    /** A game by its key, from the current scan. */
    fun byKey(key: String): Game? {
        val libs = all
        val cached = keysCache
        val map = if (cached != null && cached.first === libs) cached.second else games.associateBy { it.key }.also { keysCache = libs to it }
        return map[key]
    }

    @Volatile private var keysCache: Pair<List<PlatformLibrary>?, Map<String, Game>>? = null
}

