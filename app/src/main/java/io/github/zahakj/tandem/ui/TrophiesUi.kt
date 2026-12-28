package io.github.zahakj.tandem.ui

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Cabinet
import io.github.zahakj.tandem.data.CabinetData
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.ShelfTab
import io.github.zahakj.tandem.data.ShelvesBy
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.TrophyList
import io.github.zahakj.tandem.data.TrophyShelf
import io.github.zahakj.tandem.data.TrophyTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import io.github.zahakj.tandem.data.AskInTurn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * Trophies: the achievements of the player's games, from RetroAchievements and Steam, in one of three layouts. The
 * cabinet has a shelf for each game (CabinetUi.kt), Closest one trophy at a time, Latest what was earned day by day
 * (TrophyLayouts.kt). The other screen, or the side of the only one, has the list of the game in view (TrophyDeck.kt).
 * data/Cabinet.kt decides the order and every number; here is where the highlight is and what the buttons do. Like
 * Play next it is a page over the home, driven by its own state, with no highlight of Compose's to wait for.
 */

enum class TrophyLayout(val id: String) { Cabinet(ToolPlans.CABINET), Closest(ToolPlans.CLOSEST), Latest(ToolPlans.LATEST) }

/** How the player wants the page: Change layout's choices for it (ToolsStore), by name. */
object TrophyChoices {
    val plan: ToolPlan get() = ToolPlans.Trophies

    private fun value(id: String) = ToolsStore.of(plan).value(plan, id)
    private fun put(id: String, v: String) = ToolsStore.update(plan) { it.withValue(plan, id, v) }
    private fun put(id: String, on: Boolean) = put(id, if (on) ToolChoice.ON else ToolChoice.OFF)

    var layout: TrophyLayout
        get() = ToolsStore.of(plan).layout(plan).let { id -> TrophyLayout.entries.first { it.id == id } }
        set(v) = ToolsStore.update(plan) { it.withLayout(plan, v.id) }
    var by: ShelvesBy
        get() = value(ToolPlans.SHELVES_BY).let { id -> ShelvesBy.entries.first { it.id == id } }
        set(v) = put(ToolPlans.SHELVES_BY, v.id)
    /** Tandem's own goals. Turned off, what they were earned on is kept all the while (Trophies.check). */
    var goals: Boolean
        get() = value(ToolPlans.GOALS) == ToolChoice.ON
        set(v) = put(ToolPlans.GOALS, v)
    /** Names of trophies a game hides are shown. */
    var secrets: Boolean
        get() = value(ToolPlans.SECRETS) == ToolChoice.ON
        set(v) = put(ToolPlans.SECRETS, v)
    /** Only the trophies from here; null: from everywhere. */
    var source: FeatFrom?
        get() = value(ToolPlans.SOURCE).let { id -> FeatFrom.entries.firstOrNull { it.name.equals(id, ignoreCase = true) } }
        set(v) = put(ToolPlans.SOURCE, v?.name?.lowercase(java.util.Locale.ROOT) ?: ToolPlans.EVERYWHERE)
}

/** Everything there is to earn, gathered off the main thread: nothing here asks the network. */
object TrophyFeats {
    var all by mutableStateOf<List<Feat>>(emptyList())
        private set
    /** What the page shows: of everywhere, or of the source chosen. */
    var cabinet by mutableStateOf(CabinetData.None)
        private set
    /** Of everywhere, whatever the page is kept to: for the other places that say what is next. */
    var whole by mutableStateOf(CabinetData.None)
        private set
    /** Where there are trophies from. */
    var sources by mutableStateOf<List<FeatFrom>>(emptyList())
        private set
    /** The page is kept to this one; null: it shows them all. */
    val source: FeatFrom? get() = TrophyChoices.source.takeIf { !lifted && sources.size > 1 && it in sources }
    /** A trophy from another source was asked for: all of them show until the page is opened again. */
    internal var lifted by mutableStateOf(false)

    /** Something was gathered: an empty page before that is not said to be empty. */
    var ready by mutableStateOf(false)
        private set

    /** Achievements from elsewhere, counted in with what is gathered: the picture tests' made-up ones. */
    internal var extra: List<Feat> = emptyList()

    private fun gather(): List<Feat> {
        val made = ArrayList<Feat>()
        runCatching {
            for (e in steamGameEntries()) {
                val g = e.game ?: continue
                // Steam says which share of the players has one, not how many there are: a thousand stand for all of them.
                made += Feats.ofGame(FeatFrom.Steam, g.key, e.title, 1000, e.record.achievements.map {
                    FeatItem(it.id, it.name, it.description, it.unlocked, it.unlockedAt, (it.percent * 10).toInt(), badge = it.icon.ifBlank { it.iconGray }, secret = it.hidden)
                })
            }
        }
        made += extra
        if (TrophyChoices.goals) runCatching { made += Feats.tandem(TrophyList.withMaster, Trophies.facts(), ExtrasStore.trophies.unlocked) }
        return made
    }

    /** What the cabinets were made from: the same again leaves them as they are, and nothing on the page is made anew. */
    private data class From(val feats: List<Feat>, val by: ShelvesBy, val played: Map<String, Long>, val source: FeatFrom?)
    private var from: From? = null
    /** One at a time: each reads what is there when its turn comes, so the last to end is the newest. */
    private val turn = Mutex()

    suspend fun load() = turn.withLock {
        val made = ArrayList<Feat>()
        if (RetroAchievements.enabled) for (g in Libraries.games) {
            if (Privacy.isHidden(g) || (RetroAchievements.knownMatch(g) ?: 0) <= 0) continue
            val p = runCatching { RetroAchievements.stored(g) }.getOrNull()?.takeIf { it.total > 0 } ?: continue
            made += Feats.ofGame(FeatFrom.Retro, g.key, g.title, p.players, p.achievements.map {
                FeatItem("${it.id}-${it.order}", it.title, it.description, it.earned, raDateMs(it.earnedAt), it.awarded, it.type == "missable", it.badgeUrl.takeUnless { u -> u.endsWith("/.png") }.orEmpty(), points = it.points) // tx-ok: the service's word
            })
        }
        val feats = Feats.unique(made + gather())
        val with = feats.mapNotNullTo(HashSet()) { it.game }
        val now = From(feats, TrophyChoices.by, Libraries.games.filter { it.key in with }.associate { it.key to PlayFacts.lastPlayed(it) }, TrophyChoices.source.takeUnless { lifted })
        if (now == from) { withContext(Dispatchers.Main) { TrophiesUi.gathered() }; return@withLock }
        fun of(some: List<Feat>) = Cabinet.of(some, now.by, now.played, "Tandem") // tx-ok: a name
        val every = of(feats)
        val some = Cabinet.from(feats, now.source)
        val page = if (some.size == feats.size) every else of(some)
        withContext(Dispatchers.Main) {
            all = feats; whole = every; cabinet = page; sources = FeatFrom.entries.filter { s -> feats.any { it.from == s } }
            from = now; ready = true; TrophiesUi.gathered()
        }
    }
}

object TrophiesUi {
    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The Journal was opened from here: this page waits under it, as it was left, and is back when the Journal closes. */
    private var under by mutableStateOf(false)
    val showing: Boolean get() = open && !away && !(under && JournalUi.open) && !StatsUi.overTrophies
    private var origin: Route? = null

    /** Where the highlight is: the row within reach, the shelves (or the layout's own trophies), the list of one game. */
    enum class Zone { Reach, Main, List }

    var zone by mutableStateOf(Zone.Main)
        private set
    private var shelfKey by mutableStateOf<String?>(null)
    /** The shelf in view was gone to; before that the page stays on its first one, whichever comes in. */
    private var chosen = false
    private fun toShelf(key: String) { shelfKey = key; chosen = true }
    /** Which trophy each shelf was left on, by its key. */
    private val left = mutableStateMapOf<String, String>()
    var reachAt by mutableIntStateOf(0)
        private set
    private var lineKey by mutableStateOf<String?>(null)
    private var tabWanted by mutableStateOf(ShelfTab.Closest)
    private var listKey by mutableStateOf<String?>(null)

    val data: CabinetData get() = TrophyFeats.cabinet
    val layout: TrophyLayout get() = TrophyChoices.layout

    val shelfAt: Int get() = data.shelves.indexOfFirst { it.key == shelfKey }.coerceAtLeast(0)

    /** Within reach, of the other games: the one in view has its own nearest in the list. Its own when no other game has one. */
    val reach: List<Feat>
        get() = data.shelves.getOrNull(shelfAt).let { s -> data.reach.filter { s == null || it.from != s.from || it.game != s.game }.ifEmpty { data.reach } }.take(REACH)

    /** The trophies Closest or Latest go through. */
    val line: List<Feat> get() = if (layout == TrophyLayout.Latest) data.latest else data.closest
    val lineAt: Int get() = line.indexOfFirst { it.key == lineKey }.coerceAtLeast(0)

    fun cursor(s: TrophyShelf): Int = left[s.key]?.let { k -> s.feats.indexOfFirst { it.key == k } }?.takeIf { it >= 0 } ?: s.start

    fun shelfOf(f: Feat): TrophyShelf? = data.shelves.firstOrNull { it.from == f.from && it.game == f.game }

    /** What the layout itself points at, whatever the list does. */
    private val pointed: Feat?
        get() = when {
            layout != TrophyLayout.Cabinet -> line.getOrNull(lineAt)
            zone == Zone.Reach -> reach.getOrNull(reachAt.coerceIn(0, (reach.size - 1).coerceAtLeast(0)))
            else -> data.shelves.getOrNull(shelfAt)?.let { it.feats.getOrNull(cursor(it)) }
        }

    /** A game led to from elsewhere that this layout has no place for: its list shows until it is left. */
    private var visiting by mutableStateOf<String?>(null)

    /** The game the list is of. */
    val shelf: TrophyShelf? get() = (if (zone == Zone.List) visiting?.let { k -> data.shelves.firstOrNull { it.key == k } } else null) ?: pointed?.let { shelfOf(it) } ?: data.shelves.getOrNull(shelfAt)

    /** The one trophy in view. */
    val feat: Feat? get() = if (zone == Zone.List) list.firstOrNull { it.key == listKey } ?: pointed else pointed

    /** The tab in use: the one chosen while it has the trophy in view, else the one that does. */
    val tab: ShelfTab
        get() {
            val s = shelf ?: return tabWanted
            if (zone == Zone.List) return tabWanted
            return tabFor(s, pointed)
        }

    internal fun tabFor(s: TrophyShelf, f: Feat?): ShelfTab =
        if (f == null || s.tab(tabWanted).any { it.key == f.key }) tabWanted else if (f.earned) ShelfTab.Earned else ShelfTab.Closest
    val list: List<Feat> get() = shelf?.tab(tab).orEmpty()

    val game: Game? get() = shelf?.game?.let { k -> Libraries.games.firstOrNull { it.key == k } }

    /** The accounts are up in place of the list: asked for, or because there is nothing to list yet. */
    val accounts: Boolean get() = TrophyMore.open

    internal var ctx: Context? = null
    private var wanted: String? = null
    /** The accounts came up by themselves, over an empty cabinet: they go by themselves once it has something. */
    private var unasked = false

    /** A trophy to open on, by its key: where a tile or a panel that showed one leads. */
    fun want(key: String?) {
        wanted = key
        if (open) arrive()
    }

    fun show() {
        if (open) { away = false; under = false; return }
        zone = Zone.Main; tabWanted = ShelfTab.Closest; lineKey = null; visiting = null; listKey = null; shelfKey = null; chosen = false; reachAt = 0
        left.clear()
        TrophyMore.close(); unasked = false
        TrophyFeats.lifted = false
        origin = Nav.route
        away = false; under = false
        open = true
        gathered()
        Sounds.page()
    }

    /** The page as it opens, without opening it: what [TrophiesPreview] shows. */
    internal fun peek() {
        if (open) return
        zone = Zone.Main; tabWanted = ShelfTab.Closest; lineKey = null; visiting = null; listKey = null; shelfKey = null; chosen = false; reachAt = 0
        left.clear()
    }

    fun close() {
        if (!open) return
        if (ToolChange.inTool) ToolChange.drop()
        ToolMenu.drop(MENU)
        open = false; away = false; under = false; origin = null
    }

    /** Change layout, from the Y menu or from Tandem's own panel. */
    fun changeLayout() {
        if (!open) return
        TrophyMore.close()
        relaid(true)
        ToolChange.show(TrophyChoices.plan)
    }

    /** Another layout or choice was put on ([ToolChange]). With another layout the page starts from its beginning. */
    internal fun relaid(layoutToo: Boolean) { if (layoutToo) { zone = Zone.Main; lineKey = null; visiting = null } }

    internal fun routeIs(route: Route) { if (open && away && route == origin) away = false }

    /** The gathering finished. Every place is kept by its key, so the highlight stays on the trophy it was on. */
    internal fun gathered() {
        if (!open || !TrophyFeats.ready) return
        if (data.shelves.isEmpty()) { if (!TrophyMore.open) { TrophyMore.show(quiet = true); unasked = true }; zone = Zone.Main; return }
        if (unasked) { unasked = false; TrophyMore.close() }
        // Held by its key from here on: an order that changes under it must not change the shelf.
        if (!chosen && zone == Zone.Main || data.shelves.none { it.key == shelfKey }) shelfKey = data.shelves.first().key
        if (zone == Zone.List && list.none { it.key == listKey }) zone = Zone.Main
        if (zone == Zone.Reach && reach.isEmpty()) zone = Zone.Main
        arrive()
    }

    private fun arrive() {
        val key = wanted ?: return
        val f = data.shelves.firstNotNullOfOrNull { s -> s.feats.firstOrNull { it.key == key } } ?: run {
            // From a source the page is not kept to: it comes once they all show ([TrophiesHost] gathers again).
            if (TrophyFeats.source != null && TrophyFeats.all.any { it.key == key }) TrophyFeats.lifted = true
            return
        }
        wanted = null
        goTo(f)
    }

    /** Straight to one trophy: on its shelf, or in the layout's own row when it is there. */
    fun goTo(f: Feat) {
        val s = shelfOf(f) ?: return
        toShelf(s.key); left[s.key] = f.key; zone = Zone.Main; visiting = null
        if (layout == TrophyLayout.Cabinet) return
        if (line.any { it.key == f.key }) lineKey = f.key
        else { visiting = s.key; tabWanted = if (f.earned) ShelfTab.Earned else ShelfTab.Closest; listKey = f.key; zone = Zone.List }
    }

    private fun rtl() = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    // ------------------------------------------------------------------------------------------ moving

    /** Along the shelf, the row within reach or the layout's own row. */
    fun step(by: Int) {
        when {
            zone == Zone.Reach -> (reachAt.coerceAtMost(reach.size - 1) + by).let { if (it in reach.indices) { reachAt = it; Sounds.move() } }
            layout != TrophyLayout.Cabinet -> line.getOrNull(lineAt + by)?.let { lineKey = it.key; Sounds.move() }
            else -> { val s = data.shelves.getOrNull(shelfAt) ?: return; pickOn(s, cursor(s) + by) }
        }
    }

    /** How many trophies stand side by side where one shelf has the page to itself, else 0. */
    internal var across = 0

    /** On a shelf that stands alone up and down go from row to row. False: there is no row that way. */
    private fun rowBy(dy: Int): Boolean {
        val s = data.shelves.singleOrNull() ?: return false
        if (across <= 0) return false
        val at = cursor(s)
        val last = s.feats.lastIndex
        val to = at + dy * across
        if (to < 0 || to > last && at / across == last / across) return false
        pickOn(s, to.coerceAtMost(last))
        return true
    }

    /** From shelf to shelf; above the first is the row within reach. */
    fun shelfStep(by: Int) {
        if (zone == Zone.Reach) { if (by > 0) { zone = Zone.Main; Sounds.move() }; return }
        val to = shelfAt + by
        when {
            to in data.shelves.indices -> { toShelf(data.shelves[to].key); Sounds.move() }
            to < 0 && reach.isNotEmpty() -> { zone = Zone.Reach; reachAt = 0; Sounds.move() }
        }
    }

    fun pickOn(s: TrophyShelf, i: Int) {
        val f = s.feats.getOrNull(i) ?: return
        if (zone == Zone.Main && shelfKey == s.key && cursor(s) == i) return
        zone = Zone.Main; toShelf(s.key); left[s.key] = f.key
        Sounds.move()
    }

    /** A tap on a shelf: it comes to the front as it was left. */
    fun pickShelf(s: TrophyShelf) { if (zone != Zone.Main || shelfKey != s.key) { zone = Zone.Main; toShelf(s.key); Sounds.move() } }

    fun pickReach(i: Int) { if (zone == Zone.Reach && reachAt == i) act() else if (i in reach.indices) { zone = Zone.Reach; reachAt = i; Sounds.move() } }

    fun pickLine(i: Int) { line.getOrNull(i)?.let { if (it.key == lineKey || lineKey == null && i == 0) act() else { zone = Zone.Main; lineKey = it.key; Sounds.move() } } }

    fun pickRow(f: Feat) {
        if (zone != Zone.List) tabWanted = tab
        zone = Zone.List; follow(f); Sounds.move()
    }

    private fun follow(f: Feat) {
        listKey = f.key
        // The shelf goes along, so going back lands on the trophy just read about.
        if (layout == TrophyLayout.Cabinet) shelfOf(f)?.let { s -> toShelf(s.key); left[s.key] = f.key }
    }

    private fun tabBy(by: Int) { val tabs = shelf?.tabs ?: return; tabs.getOrNull(tabs.indexOf(tab) + by)?.let { pickTab(it) } }

    fun pickTab(t: ShelfTab) {
        if (t == tab) return
        tabWanted = t
        val f = shelf?.tab(t)?.firstOrNull()
        // On a shelf the highlight goes to the first of what the tab shows; with nothing to show the list says so.
        if (f != null) { if (zone == Zone.List || layout == TrophyLayout.Cabinet && zone == Zone.Main) follow(f) else { zone = Zone.List; listKey = f.key } } else { zone = Zone.List; listKey = null }
        Sounds.select()
    }

    /** A: into the list of the game in view; from the row within reach, to that trophy on its shelf. */
    fun act() {
        when (zone) {
            Zone.Reach -> { val f = feat ?: return; Sounds.select(); goTo(f) }
            Zone.Main -> { val f = feat ?: return; chosen = true; tabWanted = tab; listKey = f.key; zone = Zone.List; Sounds.select() }
            Zone.List -> back()
        }
    }

    /** X: the game itself. */
    fun play() {
        val g = game ?: run { Sounds.error(); return }
        val c = ctx ?: return
        close(); PlayNextUi.close()
        Launcher.launch(Host.activity ?: c, g)
    }

    /** The accounts in place of the list; again brings the list back. */
    fun more() { if (TrophyMore.open) { if (data.shelves.isNotEmpty()) { Sounds.back(); TrophyMore.close() } } else { unasked = false; TrophyMore.show() } }

    /** Y: what else there is to do here. */
    fun menu() {
        if (TrophyMore.open) { more(); return }
        val f = feat
        val s = shelf
        ToolMenu.open(MENU, buildList {
            if (s?.game != null) add(MenuAction("days", Tx.s(R.string.trophies_days), Glyph.Calendar, Palette.Peach) {
                // The day it was earned; for one still to earn, the days its game was played.
                if (f != null && f.earned && f.earnedAt > 0) { JournalUi.want(f.earnedAt); JournalUi.show() } else JournalUi.showGame(s.game)
                under = true
            })
            // Whose trophies the page shows, of those there are.
            if (TrophyFeats.sources.size > 1) add(MenuAction(
                "source", Tx.s(R.string.trophies_from), Glyph.Sources, Palette.Sky, value = TrophyText.from(TrophyFeats.source),
                choices = (listOf<FeatFrom?>(null) + TrophyFeats.sources).map { MenuChoice(TrophyText.from(it), it == TrophyFeats.source) { keepTo(it) } },
            ) { })
            add(MenuAction("finished", Tx.s(R.string.trophies_finished_games), Glyph.Checklist, Palette.Mint) { TrophyMore.close(); StatsUi.showFinished() })
            add(MenuAction("accounts", Tx.s(R.string.settings_sub_accounts), Glyph.Person, Palette.Lavender) { more() })
            add(MenuAction("layout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter) { changeLayout() })
        })
    }

    /** The page keeps to [from], now and the next time; it starts from its beginning. */
    internal fun keepTo(from: FeatFrom?) {
        relaid(true)
        chosen = false; tabWanted = ShelfTab.Closest; listKey = null; reachAt = 0
        TrophyFeats.lifted = false
        TrophyChoices.source = from
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        if (ToolMenu.onKey(code, down, repeat)) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) { val x = if (rtl()) -dx else dx; if (ToolChange.inTool) ToolChange.pad(x, dy) else if (TrophyMore.open) TrophyMore.pad(dy) else pad(x, dy) }; return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; if (ToolChange.inTool) ToolChange.a() else if (TrophyMore.open) TrophyMore.act() else act() }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        when {
            zone == Zone.List -> if (dx != 0) tabBy(dx) else {
                val l = list
                val i = l.indexOfFirst { it.key == listKey }
                l.getOrNull(i + dy)?.let { follow(it); Sounds.move() }
            }
            // Closest is a list going down, Latest a row going across: either way both ways of the D-pad go along it.
            layout != TrophyLayout.Cabinet -> step(if (dx != 0) dx else dy)
            dx != 0 -> step(dx)
            zone == Zone.Main && rowBy(dy) -> Unit
            else -> shelfStep(dy)
        }
    }

    fun back() {
        if (ToolChange.inTool) { ToolChange.b(); return }
        Sounds.back()
        when {
            TrophyMore.open && data.shelves.isNotEmpty() -> TrophyMore.close()
            zone == Zone.List && !TrophyMore.open -> { zone = Zone.Main; visiting = null }
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        if (ToolChange.inTool) return ToolChange.onButton(b)
        when (b) {
            Button.R1, Button.L1 -> if (!TrophyMore.open) tabBy(if (b == Button.R1) 1 else -1)
            Button.X -> if (!TrophyMore.open) play()
            Button.Y -> menu()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "trophies"

    /** The most trophies the row within reach has. */
    const val REACH = 4
}

/** Trophies in words. Every number comes from data/. */
object TrophyText {
    /** [parts] in a line that breaks between them, never inside one. */
    fun line(parts: List<String>): String = parts.joinToString("\u00A0\u00A0·\u00A0 ") { it.replace(' ', '\u00A0') }

    fun tab(t: ShelfTab): String = Tx.s(
        when (t) {
            ShelfTab.Closest -> R.string.trophies_view_closest
            ShelfTab.All -> R.string.trophies_view_all
            ShelfTab.Missable -> R.string.trophies_view_missable
            ShelfTab.Earned -> R.string.trophies_earned
        },
    )

    fun source(f: FeatFrom): String = when (f) {
        FeatFrom.Tandem -> "Tandem" // tx-ok: a name
        FeatFrom.Retro -> "RetroAchievements" // tx-ok: a name
        FeatFrom.Steam -> "Steam" // tx-ok: a name
    }

    fun from(f: FeatFrom?): String = f?.let { source(it) } ?: Tx.s(R.string.trophies_from_everywhere)

    /** Nothing of it is told: its game hides it, it is not earned, and the player did not ask to see such names. */
    fun secret(f: Feat): Boolean = f.secret && !f.earned && !TrophyChoices.secrets

    fun title(f: Feat): String = if (secret(f)) Tx.s(R.string.trophies_secret) else f.title
    fun detail(f: Feat): String = if (secret(f)) Tx.s(R.string.trophies_secret_how) else f.detail

    /** "12 of 30". */
    fun count(s: TrophyShelf): String = Tx.s(R.string.bar_trophies_count, s.earned, s.total)

    /**
     * Its metal, light and shade: its tier's for one of Tandem's; for a game's by how many of its players have it,
     * gold for one in twenty, silver for one in four, bronze for more, and silver where nobody said.
     */
    fun tier(f: Feat): TrophyTier = f.tier ?: Feats.percent(f).let { p -> if (p == null || p in 6..25) TrophyTier.Silver else if (p <= 5) TrophyTier.Gold else TrophyTier.Bronze }

    fun metal(f: Feat): Pair<Color, Color> = tier(f).metal()

    private fun amount(f: Feat, n: Long): String = when {
        f.seconds -> formatPlayLong(n)
        f.key in STREAKS -> Tx.p(R.plurals.stats_tile_streak_days, n.toInt(), n.toInt())
        else -> n.toString()
    }

    /** Those of Tandem's that count days in a row. */
    private val STREAKS = setOf("t:week", "t:month")

    fun held(f: Feat, long: Boolean): String? = Feats.percent(f)?.let { p ->
        if (p < 1) Tx.s(if (long) R.string.trophies_players_under else R.string.trophies_have_it_under)
        else Tx.s(if (long) R.string.trophies_players_have else R.string.trophies_have_it, p)
    }

    /** How far one of Tandem's is, in the fewest words that are true of it. */
    private fun toGo(f: Feat): String = when {
        f.goal <= 1 -> ""
        f.best && f.have > 0 -> Tx.s(R.string.trophies_best, amount(f, f.have))
        f.seconds -> Tx.s(R.string.trophies_to_go, formatPlayLong(Feats.toGo(f)))
        else -> Feats.toGo(f).toInt().let { Tx.p(R.plurals.trophies_count_to_go, it, it) }
    }

    /** The short say at the end of its row: when it was earned, or how many have it. */
    fun right(f: Feat): String = when {
        f.earned -> if (f.earnedAt > 0) Dates.main(f.earnedAt, DateKind.Added) else ""
        f.game == null -> toGo(f)
        else -> held(f, false).orEmpty()
    }

    /** Why it is within reach: the last of its game, or one most players get. */
    fun near(f: Feat): String = when {
        f.game == null -> toGo(f)
        f.left <= Feats.NEAR_LEFT -> Tx.p(R.plurals.trophies_left, f.left, f.left)
        else -> held(f, false).orEmpty()
    }

    /** What is known of it, for the one in view. */
    fun facts(f: Feat): List<String> = listOfNotNull(
        if (f.earned && f.earnedAt > 0) Tx.s(R.string.trophies_earned_on, Dates.main(f.earnedAt, DateKind.Date)) else null,
        if (f.game == null && !f.earned) toGo(f).ifBlank { null } else held(f, true),
        f.points.takeIf { it > 0 }?.let { Tx.p(R.plurals.trophies_points, it, it) },
    )

    fun none(t: ShelfTab): String = Tx.s(
        when (t) {
            ShelfTab.Missable -> R.string.trophies_none_missable
            ShelfTab.Closest -> R.string.trophies_none_locked
            ShelfTab.Earned -> R.string.trophies_none_earned
            ShelfTab.All -> R.string.trophies_none
        },
    )
}

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun TrophiesHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        TrophiesUi.ctx = ctx
        onDispose { if (TrophiesUi.ctx === ctx) TrophiesUi.ctx = null }
    }
    val libs = Libraries.all
    val view = Privacy.view
    val sessions = HomeStore.sessions
    val record = ExtrasStore.trophies
    val showing = TrophiesUi.showing
    val open = TrophiesUi.open
    LaunchedEffect(libs, view, sessions, record, open, raVersion, steamVersion, TrophyChoices.by, TrophyChoices.goals) {
        if (libs == null) return@LaunchedEffect
        snapshotFlow { Store.meta }.collectLatest { withContext(Dispatchers.Default) { runCatching { TrophyFeats.load() } } }
    }
    // The game in view is looked at again after a moment on it, as everywhere (at most every ten minutes a game).
    val game = if (showing) TrophiesUi.game else null
    LaunchedEffect(game?.key) {
        val g = game ?: return@LaunchedEffect
        delay(900)
        val had = TrophiesUi.shelf?.earned
        withContext(Dispatchers.Default) { runCatching { if (SteamUi.applies(g)) SteamAchievements.progress(g) else RetroAchievements.progress(g) } }
        withContext(Dispatchers.Default) { runCatching { TrophyFeats.load() } }
        if (had != TrophiesUi.shelf?.earned) TrophyMore.gather()
    }
    // Games played and never asked about: a cabinet that was just signed in to fills by itself, once.
    LaunchedEffect(open, raVersion) { if (open) TrophyLookUp.run() }
    // Another source was chosen.
    LaunchedEffect(TrophyChoices.source, TrophyFeats.lifted) { if (TrophyFeats.ready) withContext(Dispatchers.Default) { runCatching { TrophyFeats.load() } } }
    BackHandler(showing && !Nav.overlayOpen) { TrophiesUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> TrophiesUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { TrophiesUi.routeIs(route) }
    val more = TrophyMore.open
    LaunchedEffect(more, TrophyMore.version) { if (more) TrophyMore.load() }
    val feats = TrophyFeats.all
    LaunchedEffect(more, feats) { if (more) TrophyMore.gather() }
    PlaceTurn(showing, Modifier.fillMaxSize(), still = TrophiesUi.layout != TrophyLayout.Closest) { ToolStage(ToolChange.inTool) { TrophiesPage() } }
}

/** Make it yours, on Tools: the page itself over the home, in the layout being tried. */
@Composable
fun TrophiesPreview() {
    val up = Studio.toolHeld == TrophyChoices.plan && !TrophiesUi.open
    LaunchedEffect(up) { if (up) TrophiesUi.peek() }
    ToolPreview(up && TrophyFeats.ready) { TrophiesPage() }
}

/** Asks RetroAchievements about the games played on this handheld that it was never asked about, slowly, the last played first. */
object TrophyLookUp {
    private const val MOST = 40
    private const val PAUSE_MS = 1200L
    private val turns = AskInTurn<Game> { it.key }

    var running by mutableStateOf(false)
        private set

    suspend fun run() {
        if (!RetroAchievements.enabled || io.github.zahakj.tandem.NetGate.closed) return
        try {
            val games = withContext(Dispatchers.Default) {
                Libraries.games.filter { it.remote == null && !Privacy.isHidden(it) && RetroAchievements.consoleId(it.platform.id) != null && PlayFacts.lastPlayed(it) > 0 }
                    .sortedByDescending { PlayFacts.lastPlayed(it) }.filter { unknown(it) }.let { turns.order(it) }.take(MOST)
            }
            if (games.isEmpty()) return
            running = true
            turns.run(games, ask = { g ->
                withContext(Dispatchers.Default) { runCatching { RetroAchievements.progress(g) }; !unknown(g) }
            }) { i, last ->
                if (i % 4 == 3 || last) withContext(Dispatchers.Default) { runCatching { TrophyFeats.load() } }
                if (!last) delay(PAUSE_MS)
            }
        } finally {
            running = false
        }
    }

    private suspend fun unknown(g: Game): Boolean = when (val id = RetroAchievements.knownMatch(g)) {
        null -> true
        else -> id > 0 && RetroAchievements.stored(g) == null
    }
}
