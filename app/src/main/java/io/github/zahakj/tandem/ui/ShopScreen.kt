package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.CoverFinder
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.SortKeys
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.PcCovers
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.Show
import io.github.zahakj.tandem.remote.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.time.LocalDate

/*
 * The Shop: the games on your PC as a page of their own (remote/). The highlighted game fills the top with its art,
 * its name, how big it is and whether it is here; under it a row of what came last and a row for each system, each
 * row's last card opening all of that system. A gets a game, and its tile's ring fills while it comes; X looks a name
 * up; L1 and R1 step through the systems. The other screen shows the game as anywhere else, buttons included.
 */

object ShopUi {
    const val ID = "shop"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "library/pc"
    val route: Route get() = Route.Tool(ID)

    enum class Filter { All, Pc, Here }

    var filter by mutableStateOf(Filter.All)
    /** The system whose every game is shown, or null for the front page. */
    var system by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    /** The download whose menu is open, by its id. */
    var menuFor by mutableStateOf<String?>(null)

    /** The new address of the PC that was asked about last. */
    internal var askedMoved: String? = null

    fun open() { Nav.go(route) }
    /** Another PC's games: the place in the last one's list means nothing any more. */
    fun fresh() { filter = Filter.All; system = null; query = ""; FocusMemory.forget(route.key) }
    /** The Shop opens on [g], in its first row. */
    fun at(g: Game) { fresh(); FocusMemory.remember(route.key, "new|${g.key}") }
    /** The next look at the page puts the highlight on the first game that isn't on this device yet (just connected). */
    internal var toGet by mutableStateOf(false)
    fun downloads() { Nav.go(Route.Tool(DOWNLOADS)) }
    fun settings() { Nav.go(Route.SettingsPage(SETTINGS)) }

    /** The first rows of the menu (Y) of a game that is on the PC only. */
    fun menuActions(g: Game, close: () -> Unit): List<MenuAction> {
        val j = PcGames.jobOf(g)?.takeIf { it.stage != Stage.Done }
            ?: return if (g.remote?.archived != null) ArchiveGame.menuActions(g, close) else listOf(MenuAction("play", Tx.s(R.string.shop_menu_get), Glyph.Download, Palette.Mint, value = g.remote?.size?.takeIf { it > 0 }?.let(ShopWords::size)) { close(); ShopGet.ask(g) })
        return listOf(
            if (j.stage == Stage.Paused || j.stage == Stage.Failed) MenuAction("play", Tx.s(if (j.stage == Stage.Failed) R.string.shop_try_again else R.string.shop_resume), Glyph.Play, Palette.Mint) { close(); if (j.stage == Stage.Failed) PcGames.retry(j) else PcGames.resume(j) }
            else MenuAction("play", Tx.s(R.string.shop_pause), Glyph.Pause, Palette.Butter, value = ShopWords.percent(PcGames.progressOf(j))) { close(); PcGames.pause(j) },
            MenuAction("download", Tx.s(R.string.shop_menu_download), Glyph.Download, Palette.Sky) { close(); FocusMemory.remember(Route.Tool(DOWNLOADS).key, j.id); downloads() },
            MenuAction("cancel", Tx.s(R.string.shop_cancel_get), Glyph.Trash, Palette.Peach) { close(); PcGames.cancel(j) },
        )
    }

    /** Which games the library shows, for the menu of a list; null with no PC connected. */
    fun showAction(): MenuAction? {
        if (!PcGames.on) return null
        val label = when (PcGames.show) { Show.All -> R.string.shop_library_all; Show.Device -> R.string.shop_library_here; Show.Pc -> R.string.shop_library_pc }
        fun step(by: Int) = PcGames.show(Show.entries[(PcGames.show.ordinal + by + Show.entries.size) % Show.entries.size])
        return MenuAction("shopshow", Tx.s(R.string.shop_library), Glyph.Cloud, Palette.Sky, value = Tx.s(label), step = ::step) { step(1) }
    }

    /** The name of the downloads page for the top bar; it has no icon of its own. */
    fun crumb(id: String): String? = if (id == DOWNLOADS) Tx.s(R.string.shop_downloads) else null

    /** One line about it, for the bar: what is on its way, else how many games the PC has. */
    fun line(): String? {
        val open = PcGames.jobs.count { it.open }
        val all = PcGames.games.values.sumOf { it.size }
        return if (open > 0) Tx.p(R.plurals.shop_coming, open) else if (all > 0) Tx.p(R.plurals.shop_games, all) else null
    }
}

/** One row of the page: [games] are the first few, [total] how many there are, [platform] null for Recently added. */
private class ShopRow(val id: String, val platform: Platform?, val games: List<Game>, val total: Int)

private const val ROW = 18

/** Every game the page may show, worked out off the main thread: a long list never holds up a frame. */
private class ShopLists(val rows: List<ShopRow>, val systems: List<Platform>, val all: Map<String, List<Game>>, val any: Boolean)

private fun lists(games: Map<String, List<Game>>, filter: ShopUi.Filter): ShopLists {
    val articles = SortKeys.current()
    val shown = LinkedHashMap<String, List<Game>>()
    for ((id, l) in games) {
        val some = l.filter { g ->
            Privacy.canShow(g) && when (filter) {
                ShopUi.Filter.All -> true
                ShopUi.Filter.Pc -> PcGames.here(g) == null
                ShopUi.Filter.Here -> PcGames.here(g) != null
            }
        }
        if (some.isNotEmpty()) shown[id] = some.map { Library.nameKey(it, articles) to it }.sortedBy { it.first }.map { it.second }
    }
    val systems = shown.values.map { it.first().platform }.sortedBy { it.name.lowercase() }
    val fresh = shown.values.flatten().sortedByDescending { it.remote?.modified ?: 0L }.take(ROW)
    val rows = listOfNotNull(ShopRow("new", null, fresh, fresh.size).takeIf { fresh.isNotEmpty() }) +
        systems.map { p -> shown.getValue(p.id).let { ShopRow(p.id, p, it.take(ROW), it.size) } }
    return ShopLists(rows, systems, shown, games.values.any { it.isNotEmpty() })
}

@Composable
fun ShopScreen() {
    val route = ShopUi.route.key
    // Opened before the home had settled.
    LaunchedEffect(Unit) { PcGames.wake() }
    ShopHelps()
    if (!PcGames.on) {
        LaunchedEffect(Unit) { Selection.current = Selected.Home }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyNote(Tx.s(R.string.shop_blurb), Tx.s(R.string.shop_connect), Modifier.takesFocus(route, "connect", rememberFocusTarget(route, listOf("connect")) != null), mood = 1) { ShopConnect.open() }
        }
        return
    }
    val games = PcGames.games
    val filter = ShopUi.filter
    val libs = Libraries.all
    val view = Privacy.view
    val meta = Store.meta
    val lists by produceState<ShopLists?>(null, games, filter, libs, view, meta) { 
        val l = withContext(Dispatchers.Default) { lists(games, filter) }
        if (ShopUi.toGet && l.any) { ShopUi.toGet = false; toGet(l)?.let { FocusMemory.remember(route, it) } }
        value = l
    }
    val l = lists ?: return
    val query = ShopUi.query.trim()
    val system = ShopUi.system?.takeIf { it in l.all }
    val grid: List<Game>? by produceState<List<Game>?>(null, l, query, system) {
        value = when {
            query.isNotEmpty() -> withContext(Dispatchers.Default) { find(l.all.values.flatten(), query) }
            system != null -> l.all.getValue(system)
            else -> null
        }
    }
    BackHandler(enabled = toolActive(ShopUi.ID) && (query.isNotEmpty() || system != null)) {
        if (query.isNotEmpty()) ShopUi.query = "" else ShopUi.system = null
        Nav.focusTick++
    }
    InterceptButtons(toolActive(ShopUi.ID)) { b ->
        when (b) {
            Button.X -> { search(); true }
            Button.L1, Button.R1 -> {
                val ids = listOf<String?>(null) + l.systems.map { it.id }
                val by = if (b == Button.L1) -1 else 1
                ShopUi.query = ""
                ShopUi.system = ids[(ids.indexOf(system).coerceAtLeast(0) + by + ids.size) % ids.size]
                Nav.focusTick++
                Sounds.move()
                true
            }
            else -> false
        }
    }
    var lit by remember { mutableStateOf<Game?>(null) }
    // The big picture follows the highlight once it rests, so a held direction doesn't load every picture on the way.
    var shown by remember { mutableStateOf<Game?>(null) }
    LaunchedEffect(lit) { if (shown != null) delay(140); shown = lit }
    val g = if (grid?.isEmpty() == true) null else shown ?: (grid ?: l.rows.firstOrNull()?.games)?.firstOrNull()
    fun light(it: Game) { lit = it; Selection.current = Selected.GameItem(PcGames.here(it) ?: it) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = maxHeight
        ShopBackdrop(g, Modifier.fillMaxWidth().fillMaxHeight(HEAD + 0.02f))
        Column(Modifier.fillMaxSize()) {
            ShopHead(g, Modifier.fillMaxWidth().height(tall * HEAD).padding(start = 28.dp, end = 28.dp))
            val list = grid
            when {
                !l.any -> ShopNothing(route)
                (query.isNotEmpty() || system != null) && list != null -> ShopGrid(route, list, query, system, ::light)
                l.rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyNote(Tx.s(if (filter == ShopUi.Filter.Pc) R.string.shop_none_new else R.string.shop_none_here), Tx.s(R.string.shop_show_all), Modifier.takesFocus(route, "all", true), mood = 1) { ShopUi.filter = ShopUi.Filter.All; Nav.focusTick++ }
                }
                else -> ShopRows(route, l, tall, ::light)
            }
        }
    }
}

/** While the Shop is in front: the PC is looked for when it has moved, and what Tandem needs a word on is asked, once. */
@Composable
private fun ShopHelps() {
    val front = rememberResumed() && toolActive(ShopUi.ID)
    val open = toolActive(ShopUi.ID) && PcGames.on
    WhileShown(open) {
        PcGames.shopOpen(open);
        { PcGames.shopOpen(false) }
    }
    val free = front && Confirm.request == null && ShopConnect.page == null && ShopGet.asked == null && TextEntry.request == null
    val moved = PcGames.elsewhere.firstOrNull()
    LaunchedEffect(moved, free) {
        if (!free || moved == null || moved == ShopUi.askedMoved) return@LaunchedEffect
        val answered = { ShopUi.askedMoved = moved }
        Confirm.ask({ Tx.s(R.string.shop_connect_cert_title) }, { Tx.s(R.string.shop_moved, moved) }, { Tx.s(R.string.shop_connect) }, no = answered) { answered(); PcGames.moveTo(moved) }
        FocusMemory.remember("confirm", "yes")
    }
    val bare = PcCovers.bare && PcStore.config.asksLookUp(LocalDate.now().toEpochDay()) && PcGames.reach == Reach.Here && !PcGames.looking
    LaunchedEffect(bare, free) {
        if (!bare || !free) return@LaunchedEffect
        delay(1_200)
        // Only an answer is kept: leaving the Shop, or Tandem closing, asks again. Settings has it too.
        val sources = CoverFinder.sources().ifEmpty { return@LaunchedEffect }
        Confirm.ask({ Tx.s(R.string.shop_covers_ask) }, { Tx.s(R.string.shop_covers_detail, ShopWords.list(sources.map { it.label })) }, { Tx.s(R.string.shop_covers) }, no = { PcGames.update { it.putOff(LocalDate.now().toEpochDay()) } }) { PcGames.update { it.copy(lookUp = true) } }
        FocusMemory.remember("confirm", "yes")
    }
}

/** The tile of the first game on the page that can be got. */
private fun toGet(l: ShopLists): String? = l.rows.firstNotNullOfOrNull { r -> r.games.firstOrNull { PcGames.here(it) == null }?.let { "${r.id}|${it.key}" } }

/** Names that hold every word of [query], the ones that begin with it first. */
private fun find(games: List<Game>, query: String): List<Game> {
    val words = fold(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val q = words.joinToString(" ")
    return games.map { fold(it.title) to it }.filter { (t, _) -> words.all { it in t } }
        .sortedWith(compareBy({ !it.first.startsWith(q) }, { it.first })).map { it.second }.take(400)
}

private val Marks = Regex("\\p{M}+")
private val NotWords = Regex("[^\\p{L}\\p{N}]+")
private fun fold(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Marks, "").lowercase().replace(NotWords, " ").trim()

private fun search() {
    TextEntry.ask({ Tx.s(R.string.shop_title) }, ShopUi.query) { ShopUi.query = it.trim(); FocusMemory.forget(ShopUi.route.key); Nav.focusTick++ }
}

/** A cover here loses at most a tenth of itself to its tile; one of another shape (a wide box) is shown whole. */
internal const val WHOLE = 0.9f

/** How much of the page its head takes; the picture behind it is gone where the filters begin. */
private const val HEAD = 0.36f

/** The highlighted game's own picture behind the head, melting into the theme's ground on every side but its far one. */
@Composable
private fun ShopBackdrop(g: Game?, modifier: Modifier) {
    PcCovers.wides
    LaunchedEffect(g) { if (g?.remote != null) { delay(600); PcCovers.want(g, MediaKind.Hero) } }
    val art = g?.let { Libraries.of(it) }?.let { it.keyArt(g, LocalScreenSlot.current == ScreenSlot.Bottom) ?: it.box(g) }
    val ground = Palette.Night
    Box(modifier) {
        Crossfade(art, animationSpec = Motion.timed(360), label = "shop-art") { f ->
            if (f != null) AsyncImage(Images.fresh(f), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.7f)
            else Box(Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize()) {
            // Clear of the bar above and of the filters below: no line where it begins or ends, nothing behind their words.
            // On a light theme the picture stays paler: the words over it are dark.
            val veil = if (ground.luminance() > 0.5f) 0.62f else 0.3f
            drawRect(Brush.verticalGradient(0f to ground, 0.16f to ground.copy(alpha = veil), 0.5f to ground.copy(alpha = veil), 0.8f to ground.copy(alpha = 0.8f), 0.97f to ground, 1f to ground))
            val toEnd = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) Brush.horizontalGradient(0.25f to Color.Transparent, 0.75f to ground.copy(alpha = 0.9f))
            else Brush.horizontalGradient(0.25f to ground.copy(alpha = 0.9f), 0.75f to Color.Transparent)
            drawRect(toEnd)
        }
    }
}

/** The top of the page: the highlighted game's cover, name and facts, and on the other side the PC and what is on its way. */
@Composable
private fun ShopHead(g: Game?, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (g != null) {
            Box(Modifier.fillMaxHeight(0.86f).aspectRatio(0.78f).clip(RoundedCornerShape(14.dp))) { GameArt(g, least = WHOLE, told = true) }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(g.title, style = MaterialTheme.typography.displaySmall.forNames(), color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val m = g.meta
                Text(
                    listOfNotNull(g.platform.name, m.year?.toString(), m.genres.firstOrNull()).joinParts(),
                    style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(ShopWords.size(g.remote?.size ?: -1), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1)
                    val job = PcGames.jobOf(g)?.takeIf { it.stage != Stage.Done }
                    val color = when { job?.stage == Stage.Failed -> Palette.Peach; job != null && ShopWords.held(job) -> Palette.Butter; job != null -> Palette.Accent; PcGames.here(g) != null -> Palette.Mint; else -> Palette.Muted }
                    Text(otherCopy(g) ?: ShopWords.state(g), style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        ShopStatus(Modifier.align(Alignment.Top).padding(top = 18.dp))
    }
}

/** "Another copy is on this device", when the one here has the same name and another size. */
@Composable
private fun otherCopy(g: Game): String? {
    val here = PcGames.here(g) ?: return null
    val size = g.remote?.size ?: return null
    if (size <= 0 || g.discs.isNotEmpty() || g.remote.unpack || g.remote.folder || here.key != g.key) return null
    val other by produceState(false, g.key, here) { value = withContext(Dispatchers.IO) { here.file.isFile && here.file.length() != size && g.file.extension.lowercase() !in listOf("cue", "gdi", "m3u", "ccd", "mds") } }
    return if (other) Tx.s(R.string.shop_state_other) else null
}

/** Which PC the games are on: a quiet line, until that PC can't be reached. */
@Composable
private fun ShopStatus(modifier: Modifier) {
    val missing = when (PcGames.reach) { Reach.Private -> R.string.shop_private_title; Reach.Away -> R.string.shop_away_title; else -> R.string.shop_lost_title.takeIf { PcGames.lost > 0 } }
    val color = if (missing != null) Palette.Peach else Palette.Muted
    Row(if (missing != null) modifier.darkChip().padding(horizontal = 12.dp, vertical = 6.dp) else modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp)) { GlyphIcon(if (missing != null) Glyph.Unlink else Glyph.Monitor, color) }
        Spacer(Modifier.width(7.dp))
        Text(
            // A folder's PC goes by its address alone, which says nothing here (Settings has it).
            missing?.let { Tx.s(it) } ?: PcStore.config.name.takeIf { PcStore.config.romm && it.isNotEmpty() } ?: Tx.s(R.string.shop_settings_pc), Modifier.widthIn(max = 220.dp),
            style = MaterialTheme.typography.labelLarge, color = if (missing != null) Palette.OnChip else color, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The page's own controls, first in its list: which games, the downloads, and Try again while the PC is away. */
@Composable
private fun ShopChips(route: String, target: String?, away: Boolean) {
    val elsewhere = PcGames.elsewhere
    val lost = !away && PcGames.lost > 0
    LazyRow(Modifier.fillMaxWidth().focusRow(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (away) items(elsewhere, key = { "pc:$it" }) { host -> ShopChip(Tx.s(R.string.shop_guide_pc, host), true, Palette.Mint, Modifier.takesFocus(route, "chip:pc:$host", target == "chip:pc:$host"), action = R.string.shop_connect) { PcGames.moveTo(host) } }
        if (away) item("again") { ShopChip(Tx.s(R.string.shop_try_again), true, Palette.Peach, Modifier.takesFocus(route, "chip:again", target == "chip:again"), action = R.string.shop_try_again) { PcGames.look(force = false); PcGames.look(force = true) } }
        if (lost) item("lost") {
            ShopChip(Tx.s(R.string.shop_lost_chip), true, Palette.Peach, Modifier.takesFocus(route, "chip:lost", target == "chip:lost"), action = R.string.screens_hint_open) {
                val n = PcGames.lost
                Confirm.ask({ Tx.s(R.string.shop_lost_title) }, { Tx.p(R.plurals.shop_lost_detail, n) }, { Tx.s(R.string.shop_lost_remove) }) { PcGames.letGo() }
            }
        }
        if (PcGames.jobs.isNotEmpty()) item("downloads") {
            ShopChip(Tx.s(R.string.shop_downloads), true, Palette.Accent, Modifier.takesFocus(route, "chip:downloads", target == "chip:downloads"), ring = PcGames.jobs.any { it.open }, action = R.string.screens_hint_open) { ShopUi.downloads() }
        }
        for (f in ShopUi.Filter.entries) item(f.name) {
            val label = when (f) { ShopUi.Filter.All -> R.string.shop_filter_all; ShopUi.Filter.Pc -> R.string.shop_filter_pc; ShopUi.Filter.Here -> R.string.shop_filter_here }
            ShopChip(Tx.s(label), ShopUi.filter == f, Palette.Mint, Modifier.takesFocus(route, "chip:${f.name}", target == "chip:${f.name}")) { ShopUi.filter = f }
        }
    }
}

private fun chipKeys(away: Boolean): List<String> =
    PcGames.elsewhere.filter { away }.map { "chip:pc:$it" } + listOfNotNull("chip:again".takeIf { away }, "chip:lost".takeIf { !away && PcGames.lost > 0 }, "chip:downloads".takeIf { PcGames.jobs.isNotEmpty() }) + ShopUi.Filter.entries.map { "chip:${it.name}" }

/** The other screen says what A does on a control of the page, not on the game highlighted before it. */
private fun says(label: String, color: Color, action: Int) { Selection.current = Selected.Setting(label, "", null, color, Tx.s(action)) }

@Composable
private fun ShopChip(label: String, on: Boolean, color: Color, modifier: Modifier, ring: Boolean = false, action: Int = R.string.common_choose, onClick: () -> Unit) {
    FocusCard(modifier.height(34.dp), glow = color, shape = ButtonShape, lifts = false, onFocus = { says(label, color, action) }, onClick = onClick) {
        Row(
            Modifier.fillMaxHeight().background(if (on) color.copy(alpha = 0.28f) else Color.Transparent).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ring) Canvas(Modifier.size(14.dp)) {
                val w = 2.4.dp.toPx()
                val open = PcGames.jobs.filter { it.open }
                val f = open.sumOf { PcGames.progressOf(it).toDouble() }.toFloat() / open.size.coerceAtLeast(1)
                drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, style = Stroke(w))
                drawArc(color, -90f, 360f * f, false, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Text else Palette.Muted, maxLines = 1)
        }
    }
}

/**
 * After a popup over the page closes, the highlight goes back to the item it was opened from: as the popup goes, the
 * window may hand its focus to the first card in sight before that item asks for it.
 */
@Composable
internal fun KeepsPlace(route: String, target: String?, place: () -> Pair<Int, Int>, put: suspend (Pair<Int, Int>) -> Unit) {
    val first by androidx.compose.runtime.rememberUpdatedState(target)
    val layer = LocalLayer.current
    LaunchedEffect(route, layer) {
        var was: String? = null
        var at = place()
        snapshotFlow { layerActive(layer) }.collectLatest { active ->
            if (!active) { was = FocusMemory.get(route).orEmpty(); at = place(); return@collectLatest }
            // Opened from a popup, nothing was highlighted yet: then its first item.
            val key = was?.ifEmpty { first } ?: return@collectLatest
            was = null
            var strayed = false
            // Until it holds the focus again, or half a second.
            repeat(30) {
                androidx.compose.runtime.withFrameNanos { }
                val now = FocusMemory.holder(route)
                if (now == key) { if (strayed) put(at); return@collectLatest }
                if (now != null) { strayed = true; PageFocus.request(route, key) }
            }
        }
    }
}

@Composable
private fun ShopRows(route: String, l: ShopLists, tall: Dp, light: (Game) -> Unit) {
    val away = PcGames.reach == Reach.Away
    val chips = chipKeys(away)
    // The first game is where the page opens, not the chips above it.
    val keys = remember(l, chips) { l.rows.flatMap { r -> r.games.map { "${r.id}|${it.key}" } + listOfNotNull("${r.id}|more".takeIf { r.total > r.games.size }) } + chips }
    val target = rememberFocusTarget(route, keys)
    val at = target?.let { t -> if (t.startsWith("chip:")) 0 else l.rows.indexOfFirst { t.startsWith(it.id + "|") } + 1 } ?: 0
    val state = rememberRouteListState(route)
    KeepInView(state, at)
    KeepsPlace(route, target, { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }) { state.scrollToItem(it.first, it.second) }
    val card = (tall * 0.29f).coerceIn(110.dp, 190.dp)
    LazyColumn(Modifier.fillMaxSize().fadingEdges(state), state = state, contentPadding = PaddingValues(bottom = FocusRoom)) {
        item("chips") { ShopChips(route, target, away) }
        items(l.rows, key = { it.id }) { r ->
            Column {
                Text(
                    r.platform?.name ?: Tx.s(R.string.shop_row_new), Modifier.padding(start = 28.dp, end = 28.dp),
                    style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1,
                )
                val row = rememberRouteListState("$route/${r.id}")
                KeepInView(row, target?.takeIf { it.startsWith(r.id + "|") }?.let { t -> if (t.endsWith("|more")) r.games.size else r.games.indexOfFirst { "${r.id}|${it.key}" == t } } ?: -1)
                LazyRow(
                    Modifier.fillMaxWidth().fadingEdges(row, horizontal = true).focusRow(), state = row,
                    contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 10.dp, bottom = FocusRoom), horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(r.games, key = { it.key }) { g ->
                        val k = "${r.id}|${g.key}"
                        ShopTile(g, Modifier.height(card).aspectRatio(0.78f).takesFocus(route, k, k == target), light)
                    }
                    if (r.total > r.games.size) item("more") {
                        val k = "${r.id}|more"
                        FocusCard(Modifier.height(card).aspectRatio(0.78f).takesFocus(route, k, k == target), glow = SystemColors.of(r.id), entry = false, onFocus = { says(r.games.first().platform.name, SystemColors.of(r.id), R.string.screens_hint_open) }, onClick = { ShopUi.system = r.id; Nav.focusTick++ }) {
                            Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(Tx.s(R.string.shop_see_all), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2)
                                Text(Tx.p(R.plurals.shop_games, r.total), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopTile(g: Game, modifier: Modifier, light: (Game) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    FocusCard(modifier, glow = SystemColors.of(g.platform.id), shape = Grid.gameShape, entry = true, onFocus = { light(g) }, onClick = { ShopGet.press(ctx, g) }) { GameArt(g, fill = true, least = WHOLE, told = true) }
}

/** All of one system, or what a search found. */
@Composable
private fun ShopGrid(route: String, games: List<Game>, query: String, system: String?, light: (Game) -> Unit) {
    val spot = "$route/" + (if (query.isNotEmpty()) "?$query" else system)
    Column(Modifier.fillMaxSize()) {
        Text(
            if (query.isNotEmpty()) Tx.s(R.string.shop_results, query) else games.firstOrNull()?.platform?.name.orEmpty(), Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (games.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyNote(Tx.s(R.string.shop_no_results), Tx.s(R.string.shop_show_all), Modifier.takesFocus(spot, "all", true), mood = 2) { ShopUi.query = ""; Nav.focusTick++ }
            }
            return
        }
        val keys = remember(games) { games.map { it.key } }
        val target = rememberFocusTarget(spot, keys)
        val state = rememberRouteGridState(spot)
        val at = remember(keys, target) { keys.indexOf(target) }
        KeepInView(state, at)
        KeepsPlace(spot, target, { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }) { state.scrollToItem(it.first, it.second) }
        LazyVerticalGrid(
            GridCells.Adaptive(112.dp), Modifier.fillMaxSize().fadingEdges(state), state = state,
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 12.dp, bottom = FocusRoom),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(games, key = { it.key }) { g -> ShopTile(g, Modifier.fillMaxWidth().aspectRatio(0.78f).takesFocus(spot, g.key, g.key == target), light) }
        }
    }
}

/** Nothing found yet: still looking, not reachable, or an empty folder. */
@Composable
private fun ShopNothing(route: String) {
    val looking by remember { derivedStateOf { PcGames.looking || PcGames.reach == Reach.Unknown } }
    val away = !looking && PcGames.reach != Reach.Private && PcGames.problem != null
    val target = rememberFocusTarget(route, listOfNotNull("again", "connect".takeIf { away }))
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val (title, detail) = when {
            looking -> Tx.s(R.string.shop_looking) to (if (PcGames.found > 0) Tx.p(R.plurals.shop_found, PcGames.found) else "")
            PcGames.reach == Reach.Private -> Tx.s(R.string.shop_private_title) to Tx.s(R.string.shop_private_detail)
            PcGames.problem != null -> Tx.s(R.string.shop_away_title) to Tx.s(R.string.shop_away_detail)
            else -> Tx.s(R.string.shop_empty) to Tx.s(R.string.shop_empty_detail)
        }
        PromptCard(title, detail = detail, mood = if (looking) 0 else 2) {
            PillButton(Tx.s(R.string.shop_try_again), Palette.Mint, Modifier.takesFocus(route, "again", target == "again")) { PcGames.look(force = true) }
            if (away) PillButton(Tx.s(R.string.shop_fix_connect), Palette.Lavender, Modifier.takesFocus(route, "connect", target == "connect")) { ShopConnect.reopen() }
        }
    }
}
