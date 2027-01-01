package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.SteamAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.AskInTurn
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatGame
import io.github.zahakj.tandem.data.FeatGames
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.FeatOrder
import io.github.zahakj.tandem.data.FeatSort
import io.github.zahakj.tandem.data.FeatView
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.HowFar
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * Achievements: what the player's games have to earn, from RetroAchievements and Steam. All games in one list, and one
 * game's own, which Y on a game opens straight away. data/Feats.kt decides the order and every number; here is where
 * the highlight is and what the buttons do; AchievementsPage.kt draws it. Like Play next it is a page over the home,
 * driven by its own state, with no highlight of Compose's to wait for.
 */

/** How the player wants the page (ToolsStore), by name. */
object AchievementChoices {
    val plan: ToolPlan get() = ToolPlans.Achievements

    private fun value(id: String) = ToolsStore.of(plan).value(plan, id)
    private fun put(id: String, v: String) = ToolsStore.update(plan) { it.withValue(plan, id, v) }

    val layout: String get() = ToolsStore.of(plan).layout(plan)

    var by: FeatSort
        get() = value(ToolPlans.SORT_BY).let { id -> FeatSort.entries.first { it.id == id } }
        set(v) = put(ToolPlans.SORT_BY, v.id)
    /** Names of achievements a game hides are shown. */
    var secrets: Boolean
        get() = value(ToolPlans.SECRETS) == ToolChoice.ON
        set(v) = put(ToolPlans.SECRETS, if (v) ToolChoice.ON else ToolChoice.OFF)
    /** Only the achievements from here; null: from everywhere. */
    var source: FeatFrom?
        get() = value(ToolPlans.SOURCE).let { id -> FeatFrom.entries.firstOrNull { it.name.equals(id, ignoreCase = true) } }
        set(v) = put(ToolPlans.SOURCE, v?.name?.lowercase(java.util.Locale.ROOT) ?: ToolPlans.EVERYWHERE)
}

/** Everything there is to earn, gathered off the main thread: nothing here asks the network. */
object GameFeats {
    var all by mutableStateOf<List<Feat>>(emptyList())
        private set
    /** What the page shows: of everywhere, or of the source chosen. */
    var page by mutableStateOf(FeatGames.None)
        private set
    /** Of everywhere, whatever the page is kept to: for the other places that say what is next. */
    var whole by mutableStateOf(FeatGames.None)
        private set
    /** Where there are achievements from. */
    var sources by mutableStateOf<List<FeatFrom>>(emptyList())
        private set
    /** The page is kept to this one; null: it shows them all. */
    val source: FeatFrom? get() = AchievementChoices.source.takeIf { !lifted && sources.size > 1 && it in sources }
    /** An achievement from another source was asked for: all of them show until the page is opened again. */
    internal var lifted by mutableStateOf(false)

    /** The story of the games whose set marks it, by the game's key: its steps, and when each one done was earned. */
    var stories by mutableStateOf<Map<String, Story>>(emptyMap())
        private set
    data class Story(val steps: HowFar.Steps, val at: List<Long>)

    /** Stories from elsewhere: the picture tests' made-up ones. */
    internal var extraStories: Map<String, Story> = emptyMap()

    /** Something was gathered: an empty page before that is not said to be empty. */
    var ready by mutableStateOf(false)
        private set

    /** Achievements from elsewhere, counted in with what is gathered: the picture tests' made-up ones. */
    internal var extra: List<Feat> = emptyList()

    /** What the pages were made from: the same again leaves them as they are, and nothing on them is made anew. */
    private data class From(val feats: List<Feat>, val by: FeatSort, val played: Map<String, Long>, val source: FeatFrom?)
    private var from: From? = null
    /** One at a time: each reads what is there when its turn comes, so the last to end is the newest. */
    private val turn = Mutex()

    private fun steam(): List<Feat> = steamGameEntries().flatMap { e ->
        val g = e.game ?: return@flatMap emptyList()
        // Steam says which share of the players has one, not how many there are: a thousand stand for all of them.
        Feats.ofGame(FeatFrom.Steam, g.key, e.title, 1000, e.record.achievements.map {
            FeatItem(it.id, it.name, it.description, it.unlocked, it.unlockedAt, (it.percent * 10).toInt(), badge = it.icon.ifBlank { it.iconGray }, secret = it.hidden)
        })
    }

    private fun of(g: Game, p: RetroAchievements.Progress): List<Feat> = Feats.ofGame(FeatFrom.Retro, g.key, g.title, p.players, p.achievements.sortedWith(compareBy({ it.order }, { it.id })).map {
        FeatItem(
            idOf(it), it.title, it.description, it.earned, raDateMs(it.earnedAt), it.awarded, it.type == "missable", // tx-ok: the service's
            it.badgeUrl.takeUnless { u -> u.endsWith("/.png") }.orEmpty(), points = it.points, hardcore = it.earnedHardcore, story = it.type == "progression" || it.type == "win_condition", // tx-ok: the service's
        )
    })

    /** One game's own, from what RetroAchievements said of it. */
    fun one(g: Game, p: RetroAchievements.Progress): FeatGame? = Feats.games(of(g, p), FeatSort.Played, emptyMap()).games.firstOrNull()

    private fun idOf(a: RetroAchievements.Achievement) = "${a.id}-${a.order}"

    /** RetroAchievements' own record of [f], for its players' comments; null for one of another service. */
    fun retro(f: Feat): RetroAchievements.Achievement? {
        if (f.from != FeatFrom.Retro) return null
        val g = Libraries.byKey(f.game) ?: return null
        return RetroAchievements.cachedProgress(g)?.let { retro(f, it) }
    }

    fun retro(f: Feat, p: RetroAchievements.Progress): RetroAchievements.Achievement? = p.achievements.firstOrNull { f.key.endsWith(":${idOf(it)}") }

    suspend fun load() = turn.withLock {
        val made = ArrayList<Feat>()
        val told = HashMap(extraStories)
        if (RetroAchievements.enabled) for (g in Libraries.games) {
            if (Privacy.isHidden(g) || (RetroAchievements.knownMatch(g) ?: 0) <= 0) continue
            val p = runCatching { RetroAchievements.stored(g) }.getOrNull()?.takeIf { it.total > 0 } ?: continue
            HowFar.steps(p.achievements.map { it.type to it.earned })?.let { s ->
                // Several endings earned are one end, the first.
                val end = p.achievements.filter { it.type == "win_condition" && it.earned }.minOfOrNull { raDateMs(it.earnedAt) } // tx-ok: the service's word
                told[g.key] = Story(s, (p.achievements.filter { it.type == "progression" && it.earned }.map { raDateMs(it.earnedAt) } + listOfNotNull(end)).filter { it > 0 }.sorted()) // tx-ok: the service's word
            }
            made += of(g, p)
        }
        runCatching { made += steam() }
        if (told != stories) withContext(Dispatchers.Main) { stories = told }
        val feats = Feats.unique(made + extra)
        val with = feats.mapTo(HashSet()) { it.game }
        val now = From(feats, AchievementChoices.by, Libraries.games.filter { it.key in with }.associate { it.key to PlayFacts.lastPlayed(it) }, AchievementChoices.source.takeUnless { lifted })
        if (now == from) { withContext(Dispatchers.Main) { AchievementsUi.gathered() }; return@withLock }
        val every = Feats.games(feats, now.by, now.played)
        val some = Feats.from(feats, now.source)
        val shown = if (some.size == feats.size) every else Feats.games(some, now.by, now.played)
        withContext(Dispatchers.Main) {
            all = feats; whole = every; page = shown; sources = FeatFrom.entries.filter { s -> feats.any { it.from == s } }
            from = now; ready = true; AchievementsUi.gathered()
        }
    }
}

object AchievementsUi {
    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The Journal was opened from here: this page waits under it, as it was left, and is back when the Journal closes. */
    private var under by mutableStateOf(false)
    val showing: Boolean get() = open && !away && !(under && JournalUi.open)
    private var origin: Route? = null

    /** Where the highlight is: the games, or one game's own list. */
    enum class Zone { Games, List }

    var zone by mutableStateOf(Zone.Games)
        private set
    private var gameKey by mutableStateOf<String?>(null)
    /** The game in view was gone to; before that the page stays on its first one, whichever comes in. */
    private var chosen = false
    /** Which achievement each game's list was left on, by the game's key. */
    private val left = mutableStateMapOf<String, String>()
    private var viewWanted by mutableStateOf(FeatView.Closest)
    /** Kept until Tandem closes, as it was in the lists before this one. */
    var order by mutableStateOf(FeatOrder.Likeliest)
        private set

    /** Opened on this game (Y on it): B closes the page, there is no list of games to go back to. */
    var only by mutableStateOf<Game?>(null)
        private set
    /** Its service was asked and has answered, or could not be reached ([failed]). */
    var answered by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    /** A is held on a row: the highlight gives a little. */
    var pressed by mutableStateOf(false)
        private set

    val data: FeatGames get() = GameFeats.page

    val gameAt: Int get() = data.games.indexOfFirst { it.key == gameKey }.let { if (it < 0 && only == null) 0 else it }
    /** The game in view; null while there is nothing known of the one asked for. */
    val shelf: FeatGame? get() = (if (latest) latestFeat?.let { f -> data.games.firstOrNull { it.game == f.game && it.from == f.from } } else null) ?: data.games.getOrNull(gameAt)

    /** Every badge of the game in view stands on the art's side; on a small screen they are the page ([wallIsPage]). */
    val wall: Boolean get() = AchievementChoices.layout == ToolPlans.WALL && !accounts
    /** The wall is drawn as the page itself, with the highlight on it: told by the page, which knows its room. */
    internal var wallIsPage by mutableStateOf(false)
    /** How many badges stand side by side there. */
    internal var wallAcross = 1
    private var wallKey by mutableStateOf<String?>(null)
    /** Which badge of the wall the highlight is on: that of the list, or its own where the wall is the page. */
    val wallAt: Int get() {
        val s = shelf ?: return -1
        val key = if (zone == Zone.List) feat?.key else if (wallIsPage) wallKey ?: left[s.key] else return -1
        return s.feats.indexOfFirst { it.key == key }.let { if (it < 0 && zone == Zone.Games) s.earned.coerceAtMost(s.feats.lastIndex) else it }
    }
    private val onWall: Boolean get() = wall && wallIsPage && zone == Zone.Games && shelf != null

    /** What was earned, day by day, in place of the games. With nothing earned the games show. */
    val latest: Boolean get() = AchievementChoices.layout == ToolPlans.LATEST && zone == Zone.Games && only == null && data.latest.isNotEmpty()
    private var latestKey by mutableStateOf<String?>(null)
    val latestAt: Int get() = data.latest.indexOfFirst { it.key == latestKey }.coerceAtLeast(0)
    private val latestFeat: Feat? get() = data.latest.getOrNull(latestAt)
    private class Days(val of: List<Feat>, val zone: java.time.ZoneId, val firsts: List<Int>)
    private var days: Days? = null
    /** Where in the newest another day begins. */
    val latestDays: List<Int> get() {
        val l = data.latest
        val z = JournalData.zone
        return (days?.takeIf { it.of === l && it.zone == z } ?: Days(l, z, Feats.days(l, z)).also { days = it }).firsts
    }
    val view: FeatView get() = shelf.let { s -> if (s == null || viewWanted in s.views) viewWanted else FeatView.All }

    private class Listed(val of: FeatGame, val view: FeatView, val order: FeatOrder, val list: List<Feat>)
    private var listed: Listed? = null

    /** What the list of the game in view holds: sorted once for as long as it is the same. */
    val list: List<Feat>
        get() {
            val s = shelf ?: return emptyList()
            val v = view
            val o = order
            listed?.let { if (it.of === s && it.view == v && it.order == o) return it.list }
            return s.view(v, o).also { listed = Listed(s, v, o, it) }
        }
    val listAt: Int get() { val k = shelf?.let { left[it.key] }; return list.let { l -> l.indexOfFirst { it.key == k }.let { if (it < 0 && l.isNotEmpty()) 0 else it } } }
    /** The one achievement in view. */
    val feat: Feat? get() = if (zone == Zone.List) list.getOrNull(listAt) else if (latest) latestFeat else if (onWall) shelf?.feats?.getOrNull(wallAt) else null

    val game: Game? get() = shelf?.let { Libraries.byKey(it.game) } ?: only

    /** The accounts are up in place of the list: asked for, or because there is nothing to list yet. */
    val accounts: Boolean get() = if (open) AchievementAccounts.open else leftOnAccounts
    /** They were up as the page closed: it leaves as it was, though they close at once. */
    private var leftOnAccounts by mutableStateOf(false)

    internal val hosts = PageHosts()
    private val ctx: Context? get() = hosts.ctx
    private var wanted: String? = null
    /** The accounts came up by themselves, over an empty page: they go by themselves once it has something. */
    private var unasked = false
    val bare: Boolean get() = accounts && data.games.isEmpty()

    /** An achievement to open on, by its key: where a tile or a panel that showed one leads. */
    fun want(key: String?) {
        wanted = key
        if (open) arrive()
    }

    /** The Journal under this page is back as it was: what was opened over it from here is gone. */
    internal fun uncover() { under = false }

    private fun begin() {
        zone = Zone.Games; viewWanted = FeatView.Closest; gameKey = null; chosen = false; only = null; answered = false; failed = false; pressed = false; leftOnAccounts = false
        left.clear(); latestKey = null; wallKey = null
    }

    /** Another layout or choice was put on ([ToolChange]): the page from its beginning. */
    internal fun relaid(layoutToo: Boolean) {
        if (layoutToo && only == null) { zone = Zone.Games; latestKey = null; wallKey = null }
        chosen = chosen && layoutToo
    }

    private val changing: Boolean get() = ToolChange.plan == AchievementChoices.plan

    /** The layouts and choices, tried on the page itself. */
    fun changeLayout() { if (open) ToolChange.show(AchievementChoices.plan) }

    fun show() {
        if (open && only == null) { away = false; under = false; return }
        come {}
    }

    /** One game's own list, from Y on it. */
    fun showGame(g: Game) = come {
        only = g
        gameKey = Feats.keyOf(if (SteamUi.applies(g)) FeatFrom.Steam else FeatFrom.Retro, g.key)
        chosen = true
        GameFeats.lifted = true
        enter()
    }

    private fun come(then: () -> Unit) {
        begin()
        AchievementAccounts.close(); unasked = false
        GameFeats.lifted = false
        then()
        origin = Nav.route
        away = false; under = false
        open = true
        gathered()
        Sounds.page()
    }

    /** The page as it opens, without opening it: what [AchievementsPreview] shows. */
    internal fun peek() { if (!open) begin() }

    fun close() {
        if (!open) return
        if (changing) ToolChange.drop()
        ToolMenu.drop(MENU)
        leftOnAccounts = accounts
        open = false; away = false; under = false; origin = null; pressed = false
    }

    internal fun routeIs(route: Route) { if (open && away && route == origin) away = false }

    /** The gathering finished. Every place is kept by its key, so the highlight stays on the achievement it was on. */
    internal fun gathered() {
        if (!open || !GameFeats.ready) return
        if (only != null) { if (zone == Zone.List && shelf != null && shelf?.key !in left) enter(); return }
        if (data.games.isEmpty()) { if (!accounts) { AchievementAccounts.show(quiet = true); unasked = true }; zone = Zone.Games; return }
        if (unasked) { unasked = false; AchievementAccounts.close() }
        // Held by its key from here on: an order that changes under it must not change the game.
        if (!chosen && zone == Zone.Games || data.games.none { it.key == gameKey }) { gameKey = data.games.first().key; if (zone == Zone.List) zone = Zone.Games }
        arrive()
    }

    private fun arrive() {
        val key = wanted ?: return
        val f = data.games.firstNotNullOfOrNull { s -> s.feats.firstOrNull { it.key == key } } ?: run {
            // From a source the page is not kept to: it comes once they all show ([AchievementsHost] gathers again).
            if (GameFeats.source != null && GameFeats.all.any { it.key == key }) GameFeats.lifted = true
            return
        }
        wanted = null
        goTo(f)
    }

    /** Straight to one achievement, in its game's list. */
    fun goTo(f: Feat) {
        gameKey = Feats.keyOf(f.from, f.game); chosen = true
        viewWanted = if (f.earned) FeatView.Earned else FeatView.Closest
        left[gameKey!!] = f.key
        zone = Zone.List
    }

    /** Into the list of the game in view, on the view that has something. */
    private fun enter() {
        val s = shelf
        viewWanted = if (s != null && s.done) FeatView.Earned else FeatView.Closest
        zone = Zone.List
        if (s != null) list.firstOrNull()?.let { left[s.key] = it.key }
    }

    // ------------------------------------------------------------------------------------------ moving

    /** [by] rows on; a long way stops at the last. */
    fun step(by: Int) {
        if (latest) {
            val l = data.latest
            val to = if (by in -1..1) latestAt + by else (latestAt + by).coerceIn(0, l.lastIndex)
            pickLatest(to, open = false)
            return
        }
        val (at, last) = if (zone == Zone.List) listAt to list.lastIndex else gameAt to data.games.lastIndex
        if (at < 0) return
        val to = if (by in -1..1) at + by else (at + by).coerceIn(0, last)
        if (to == at || to !in 0..last) return
        if (zone == Zone.List) left[shelf!!.key] = list[to].key else { gameKey = data.games[to].key; chosen = true }
        Sounds.move()
    }

    /** One of the newest: the highlight comes to it, and where it already is it opens ([open]). */
    fun pickLatest(i: Int, open: Boolean = true) {
        if (i == latestAt) { if (open) act(); return }
        latestKey = data.latest.getOrNull(i)?.key ?: return
        Sounds.move()
    }

    /** The first of the day before or after, by [by]. */
    private fun dayBy(by: Int) {
        val days = latestDays
        val n = days.indexOfLast { it <= latestAt }
        days.getOrNull(n + by)?.let { pickLatest(it, open = false) } ?: Sounds.error()
    }

    /** Over the badges, where the wall is the page. */
    private fun wallBy(dx: Int, dy: Int) {
        val s = shelf ?: return
        val across = wallAcross.coerceAtLeast(1)
        val at = wallAt
        val to = when {
            dy > 0 && at + across > s.feats.lastIndex -> if (at / across < s.feats.lastIndex / across) s.feats.lastIndex else return
            else -> at + dx + dy * across
        }
        pickBadge(to, open = false)
    }

    /** A badge of the wall touched. Beside a list the list goes to it, in the view that has it. */
    fun pickBadge(i: Int, open: Boolean = true) {
        val s = shelf ?: return
        val f = s.feats.getOrNull(i) ?: return
        if (zone == Zone.List) { if (feat?.key != f.key) { if (list.none { it.key == f.key }) viewWanted = FeatView.All; left[s.key] = f.key; Sounds.move() } else if (open) act(); return }
        if (!wallIsPage) { if (open) act(); return }
        if (i == wallAt) { if (open) act(); return }
        wallKey = f.key
        Sounds.move()
    }

    /** A tap on a game: the highlight comes to it, and the next tap opens it. */
    fun pickGame(i: Int) { if (i == gameAt) act() else data.games.getOrNull(i)?.let { gameKey = it.key; chosen = true; Sounds.move() } }

    fun pickFeat(i: Int) { val s = shelf ?: return; if (i == listAt) act() else list.getOrNull(i)?.let { left[s.key] = it.key; Sounds.move() } }

    private fun viewBy(by: Int) { val views = shelf?.views ?: return; views.getOrNull(views.indexOf(view) + by)?.let(::pickView) }

    fun pickView(v: FeatView) {
        val s = shelf ?: return
        if (v == view) return
        viewWanted = v
        list.firstOrNull()?.let { left[s.key] = it.key }
        Sounds.select()
    }

    fun orderBy(o: FeatOrder) {
        val s = shelf ?: return
        order = o
        list.firstOrNull()?.let { left[s.key] = it.key }
    }

    /** Whether A on the achievement in view has something to show: what other players say of it. */
    val hints: Boolean get() = zone == Zone.List && feat?.from == FeatFrom.Retro

    /** A: into the game's list; in it, what other players say of the achievement. */
    fun act() {
        if (latest || onWall) { goTo(feat ?: return); Sounds.select(); return }
        if (zone == Zone.Games) { if (shelf == null) return; chosen = true; enter(); Sounds.select(); return }
        val f = feat ?: return
        val g = game ?: return
        val a = GameFeats.retro(f) ?: return
        Sounds.select()
        RaHintsPopup.open(g, a)
    }

    /** X: the game itself. */
    fun play() {
        val g = game ?: run { Sounds.error(); return }
        val c = ctx ?: return
        close(); PlayNextUi.close()
        Launcher.launch(Host.activity ?: c, g)
    }

    /** The accounts in place of the list; again brings the list back. */
    fun more() { if (accounts) { if (!bare) { Sounds.back(); AchievementAccounts.close() } } else { unasked = false; AchievementAccounts.show() } }

    /** Asks the service of the game in view again. */
    fun lookAgain() {
        val g = game ?: return
        Toasts.show(Tx.s(R.string.accounts_ra_list_asking))
        MainScope().launch {
            val ok = ask(g, again = true)
            if (only != null) told(ok)
            Toasts.show(
                if (!ok) Tx.s(if (NetGate.closed) R.string.accounts_ra_list_private else R.string.accounts_ra_list_failed)
                else shelf?.let { FeatText.count(it) } ?: Tx.s(R.string.achievements_none),
            )
        }
    }

    /** Asks [g]'s service and gathers what it said. False: it could not be reached. */
    internal suspend fun ask(g: Game, again: Boolean = false): Boolean = withContext(Dispatchers.Default) {
        runCatching {
            if (SteamUi.applies(g)) (if (again) SteamAchievements.progress(g, 0) else SteamAchievements.progress(g)) != null
            else (if (again) RetroAchievements.progress(g, 0) else RetroAchievements.progress(g)) != null
        }.getOrDefault(false).also { runCatching { GameFeats.load() } }
    }

    internal fun told(ok: Boolean) { answered = true; failed = !ok }

    /** Y: what else there is to do here. */
    fun menu() {
        if (accounts) { more(); return }
        val f = feat
        val s = shelf
        ToolMenu.open(MENU, buildList {
            if (zone == Zone.List && s != null) {
                add(MenuAction("order", Tx.s(R.string.achievements_sort), Glyph.Sort, Palette.Sky, value = FeatText.order(order),
                    choices = FeatOrder.entries.filter { it != FeatOrder.Points || s.points > 0 }.map { o -> MenuChoice(FeatText.order(o), o == order) { orderBy(o) } }) { })
                if (s.points > 0) add(MenuAction("points", Tx.s(R.string.achievements_points_title), Glyph.Star, Palette.Butter, value = Tx.s(R.string.bar_trophies_count, s.pointsEarned, s.points), sub = FeatText.modes(s)) { Toasts.show(FeatText.modes(s) ?: FeatText.count(s)) })
                add(MenuAction("again", Tx.s(R.string.accounts_steam_look_again), Glyph.Refresh, Palette.Mint) { lookAgain() })
            } else if (s != null) {
                if (!latest) add(MenuAction("sort", Tx.s(R.string.achievements_sort), Glyph.Sort, Palette.Sky, value = FeatText.sort(AchievementChoices.by),
                    choices = FeatSort.entries.map { b -> MenuChoice(FeatText.sort(b), b == AchievementChoices.by) { chosen = false; AchievementChoices.by = b } }) { })
                // Whose achievements the page shows, of those there are.
                if (GameFeats.sources.size > 1) add(MenuAction(
                    "source", Tx.s(R.string.achievements_from), Glyph.Sources, Palette.Mint, value = FeatText.from(GameFeats.source),
                    choices = (listOf<FeatFrom?>(null) + GameFeats.sources).map { MenuChoice(FeatText.from(it), it == GameFeats.source) { keepTo(it) } },
                ) { })
            }
            // It could not be reached: the way to ask once more.
            if (s == null && game != null) add(MenuAction("again", Tx.s(R.string.accounts_steam_look_again), Glyph.Refresh, Palette.Mint) { lookAgain() })
            if (s != null) add(MenuAction("days", Tx.s(R.string.achievements_days), Glyph.Calendar, Palette.Peach) {
                // The day it was earned; for one still to earn, the days its game was played.
                if (f != null && f.earned && f.earnedAt > 0) { JournalUi.want(f.earnedAt); JournalUi.show() } else JournalUi.showGame(s.game)
                under = true
            })
            if (GameFeats.all.any { it.secret }) add(MenuAction("secrets", Tx.s(R.string.achievements_secrets), Glyph.EyeOff, Palette.Lavender, value = Tx.s(if (AchievementChoices.secrets) R.string.achievements_secrets_shown else R.string.achievements_secrets_hidden),
                choices = listOf(false, true).map { on -> MenuChoice(Tx.s(if (on) R.string.achievements_secrets_shown else R.string.achievements_secrets_hidden), on == AchievementChoices.secrets) { AchievementChoices.secrets = on } }) { })
            if (zone == Zone.Games) add(MenuAction("finished", Tx.s(R.string.achievements_finished_games), Glyph.Checklist, Palette.Mint) { AchievementAccounts.close(); JournalUi.showFinished(); under = true })
            add(MenuAction("accounts", Tx.s(R.string.settings_sub_accounts), Glyph.Person, Palette.Lavender) { more() })
            add(MenuAction("layout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter) { changeLayout() })
        })
    }

    /** The page keeps to [from], now and the next time; it starts from its beginning. */
    internal fun keepTo(from: FeatFrom?) {
        zone = Zone.Games; chosen = false
        GameFeats.lifted = false
        AchievementChoices.source = from
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; pressed = false; return false }
        if (ToolMenu.onKey(code, down, repeat)) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) { pressed = false; val x = if (rtl()) -dx else dx; if (changing) ToolChange.pad(x, dy) else if (onWall) wallBy(x, dy) else if (accounts) AchievementAccounts.pad(dy) else if (dy != 0) step(dy) else if (zone == Zone.List && repeat == 0) viewBy(if (rtl()) -dx else dx) }; return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) { aDown = true; pressed = true } else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; pressed = false; if (changing) ToolChange.a() else if (accounts) AchievementAccounts.act() else act() }
        return true
    }

    private fun rtl() = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    fun back() {
        if (changing) { ToolChange.b(); return }
        Sounds.back()
        when {
            accounts && !bare -> AchievementAccounts.close()
            zone == Zone.List && !accounts && only == null -> { wallKey = feat?.key; zone = Zone.Games }
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        if (changing && b != Button.Screenshot && b != Button.Clip) return ToolChange.onButton(b)
        when (b) {
            Button.R1, Button.L1 -> { val by = if (b == Button.R1) 1 else -1; if (!accounts) { if (zone == Zone.List) viewBy(by) else if (latest) dayBy(by) else if (onWall) { wallKey = null; step(by) } else step(by * PAGE) } }
            Button.X -> if (!accounts) play()
            Button.Y -> if (!bare) menu()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "achievements"

    /** How much of the only screen's width the art beside the list takes; 0 where it is a band over it. */
    var artPart by io.github.zahakj.tandem.data.mutableFloatStateOf(0f)
        internal set
    /** How many games L1 and R1 go past. */
    private const val PAGE = 6
}

/** Achievements in words. Every number comes from data/. */
object FeatText {
    fun view(v: FeatView): String = Tx.s(
        when (v) {
            FeatView.Closest -> R.string.achievements_view_closest
            FeatView.All -> R.string.achievements_view_all
            FeatView.Missable -> R.string.achievements_view_missable
            FeatView.Earned -> R.string.achievements_earned
        },
    )

    fun sort(s: FeatSort): String = Tx.s(
        when (s) {
            FeatSort.Played -> R.string.achievements_by_played
            FeatSort.Earned -> R.string.achievements_by_earned
            FeatSort.Nearest -> R.string.achievements_by_nearest
            FeatSort.Latest -> R.string.achievements_by_latest
        },
    )

    fun order(o: FeatOrder): String = Tx.s(
        when (o) {
            FeatOrder.Likeliest -> R.string.achievements_order_likeliest
            FeatOrder.Rarest -> R.string.accounts_ra_list_sort_rarity
            FeatOrder.Points -> R.string.accounts_ra_list_sort_points
            FeatOrder.Own -> R.string.accounts_ra_list_sort_default
        },
    )

    fun source(f: FeatFrom): String = when (f) {
        FeatFrom.Retro -> "RetroAchievements" // tx-ok: a name
        FeatFrom.Steam -> "Steam" // tx-ok: a name
    }

    fun from(f: FeatFrom?): String = f?.let { source(it) } ?: Tx.s(R.string.achievements_from_everywhere)

    /** Nothing of it is told: its game hides it, it is not earned, and the player did not ask to see such names. */
    fun secret(f: Feat): Boolean = f.secret && !f.earned && !AchievementChoices.secrets

    fun title(f: Feat): String = if (secret(f)) Tx.s(R.string.achievements_secret) else f.title
    fun detail(f: Feat): String = if (secret(f)) Tx.s(R.string.achievements_secret_how) else f.detail

    /** "12 of 30". */
    fun count(s: FeatGame): String = Tx.s(R.string.bar_trophies_count, s.earned, s.total)

    /** The quiet line under a game's name: "12 of 30", or that all or none are earned. */
    fun state(s: FeatGame): String = when {
        s.done && s.total > 1 -> Tx.p(R.plurals.achievements_all_earned, s.total, s.total)
        s.earned == 0 -> Tx.s(R.string.achievements_none_yet)
        else -> count(s)
    }

    /** "9 hardcore · 3 softcore", of what is earned; null where the service knows no such thing. */
    fun modes(s: FeatGame): String? {
        val had = s.feats.filter { it.earned && it.hardcore != null }
        if (had.isEmpty()) return null
        val hard = had.count { it.hardcore == true }
        return listOfNotNull(
            hard.takeIf { it > 0 }?.let { Tx.p(R.plurals.accounts_ra_list_hardcore, it) }, (had.size - hard).takeIf { it > 0 }?.let { Tx.p(R.plurals.accounts_ra_list_softcore, it) },
        ).joinParts()
    }

    private fun held(f: Feat): String? = Feats.percent(f)?.let { p -> if (p < 1) Tx.s(R.string.achievements_players_under) else Tx.s(R.string.achievements_players_have, p) }

    /** The one note at the end of its row: the day it was earned, that it can be missed, or how many have it. */
    fun end(f: Feat): String = when {
        f.earned -> if (f.earnedAt > 0) Dates.main(f.earnedAt, DateKind.Added) else ""
        f.missable -> Tx.s(R.string.achievements_view_missable)
        else -> Feats.percent(f)?.let { p -> if (p < 1) Tx.s(R.string.achievements_under_one) else Tx.s(R.string.common_percent, p) }.orEmpty()
    }

    /** Why it is within reach: the last of its game, or one most players get. */
    fun near(f: Feat): String = if (f.left <= Feats.NEAR_LEFT) Tx.p(R.plurals.achievements_left, f.left, f.left)
        else Feats.percent(f)?.let { p -> if (p < 1) Tx.s(R.string.achievements_have_it_under) else Tx.s(R.string.achievements_have_it, p) }.orEmpty()

    /** What is known of it, for the one in view. */
    fun facts(f: Feat): List<String> = listOfNotNull(
        if (f.earned && f.earnedAt > 0) Tx.s(R.string.achievements_earned_on, Dates.main(f.earnedAt, DateKind.Date)) else if (f.earned) Tx.s(R.string.achievements_earned) else null,
        "Hardcore".takeIf { f.earned && f.hardcore == true }, // tx-ok: RetroAchievements' own word
        if (!f.earned && f.missable) Tx.s(R.string.achievements_view_missable) else null,
        held(f),
        f.points.takeIf { it > 0 }?.let { Tx.p(R.plurals.achievements_points, it, it) },
    )

    fun none(v: FeatView): String = Tx.s(
        when (v) {
            FeatView.Missable -> R.string.achievements_none_missable
            FeatView.Closest -> R.string.achievements_none_locked
            FeatView.Earned -> R.string.achievements_none_yet
            FeatView.All -> R.string.achievements_none
        },
    )
}

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun AchievementsHost() {
    AchievementsUi.hosts.Here()
    val libs = Libraries.all
    val view = Privacy.view
    val sessions = HomeStore.sessions
    val showing = AchievementsUi.showing
    val open = AchievementsUi.open
    LaunchedEffect(libs, view, sessions, open, raVersion, steamVersion, AchievementChoices.by) {
        if (libs == null) return@LaunchedEffect
        snapshotFlow { Store.meta }.collectLatest { withContext(Dispatchers.Default) { runCatching { GameFeats.load() } } }
    }
    // The game in view is looked at again after a moment on it, as everywhere (at most every ten minutes a game). One
    // that was asked for by name is looked at right away.
    val game = if (showing) AchievementsUi.game else null
    val only = AchievementsUi.only
    LaunchedEffect(game?.key, only?.key) {
        val g = game ?: return@LaunchedEffect
        if (only == null) delay(900)
        val had = AchievementsUi.shelf?.earned
        val ok = AchievementsUi.ask(g)
        if (only != null) AchievementsUi.told(ok)
        if (had != AchievementsUi.shelf?.earned) AchievementAccounts.gather()
    }
    // Games played and never asked about: a page that was just signed in to fills by itself, once.
    LaunchedEffect(open, raVersion) { if (open) AchievementLookUp.run() }
    // Another source was chosen.
    LaunchedEffect(AchievementChoices.source, GameFeats.lifted) { if (GameFeats.ready) withContext(Dispatchers.Default) { runCatching { GameFeats.load() } } }
    // Made as the page comes up: a home drawn anew since the start would else have B before it.
    if (showing) BackHandler(!Nav.overlayOpen) { AchievementsUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> AchievementsUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { AchievementsUi.routeIs(route) }
    val more = AchievementAccounts.open
    LaunchedEffect(more, AchievementAccounts.version) { if (more) AchievementAccounts.load() }
    val feats = GameFeats.all
    LaunchedEffect(more, feats) { if (more) AchievementAccounts.gather() }
    PlaceTurn(showing, Modifier.fillMaxSize(), start = true) { ToolStage(ToolChange.plan == AchievementChoices.plan) { AchievementsPage() } }
}

/** Make it yours, on Tools: the page itself over the home, with the choices being tried. */
@Composable
fun AchievementsPreview() {
    val up = Studio.toolHeld == AchievementChoices.plan && !AchievementsUi.open
    LaunchedEffect(up) { if (up) AchievementsUi.peek() }
    ToolPreview(up && GameFeats.ready) { AchievementsPage() }
}

/** Asks RetroAchievements about the games played on this handheld that it was never asked about, slowly, the last played first. */
object AchievementLookUp {
    private const val MOST = 40
    private const val PAUSE_MS = 1200L
    private val turns = AskInTurn<Game> { it.key }

    var running by mutableStateOf(false)
        private set

    suspend fun run() {
        if (!RetroAchievements.enabled || NetGate.closed) return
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
                if (i % 4 == 3 || last) withContext(Dispatchers.Default) { runCatching { GameFeats.load() } }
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
