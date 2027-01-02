package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * Library, the power view (the "list" layout): every game in one fast list with the tools to cut it down. The filter
 * chips over it (system, genre, decade, rating, status, played, favourites) are search's own, so a filter set here is
 * set there too; L1 / R1 change the order (name, recent, most played, year, rating, recently added, system) and the
 * value at each row's end follows it; L2 / R2 jump by letter; X types to find a game in what is shown and A on a
 * result lands on it here. The highlighted game's art, facts, story and play stats fill the pane beside the list.
 */

private const val LIB = LayoutFocus.LIBRARY
/** The row that gets the times ([TimesRow]); no game's key. */
private const val LIB_TIMES = "times"

/** The Library home. Composed by [HomeLayout] when there are games. */
@Composable
internal fun LibraryHome(libs: List<PlatformLibrary>) {
    val ctx = LocalContext.current
    val route = Route.Home.key
    val all = fromLibrary(libs, io.github.zahakj.tandem.Privacy.view) { Collections.visibleGames() }
    val own = io.github.zahakj.tandem.data.OwnStore.data
    val views = fromLibrary(all, own) { val tidied = HashMap<String, String>(); all.map { it to Collections.filterView(it, tidied) } }
    val filter = SearchState.filter
    val sort = Store.settings.sort
    val kept = remember(views, filter) {
        // With no filter set, search shows nothing (it waits for letters); the Library shows everything.
        if (!filter.active) views.map { it.first }
        else SearchFilter.results(views, "", filter, Int.MAX_VALUE, { "" }, { it.second }).first.map { it.first }
    }
    val shown = fromLibrary(kept, sort, own) { Library.sorted(kept, sort) }
    val latestKept = rememberUpdatedState(kept)
    val keys = remember(shown) { shown.map { LIB + it.key } }
    // Read only where it is needed (the pane, the shoulders), so a step down the list recomposes neither the list nor its
    // header.
    val focusedKey = remember { mutableStateOf(FocusMemory.get(route)?.takeIf { it in keys } ?: keys.firstOrNull()) }
    fun focused(): Game? = shown.firstOrNull { LIB + it.key == focusedKey.value } ?: shown.firstOrNull()
    val state = rememberLazyListState()
    // What the home had highlighted may be no row here (a system, a game the filters hide): the first row stands in for
    // it. The dock's apps are further down this list.
    val rows = rememberUpdatedState(keys)
    // Over games without a time: the row that gets the times, or how far that has got.
    val looked = remember(views) { views.map { it.second } }
    val times = GameTimes.ask(filter, "", looked)
    val offered = rememberUpdatedState(times == GameTimes.Ask.Offer)
    val known = remember { { key: String -> key in rows.value || key.startsWith("app:") || (key == LIB_TIMES && offered.value) } }
    // The highlight is on a filter's chip, or in its sheet: it stays there, whatever the filter leaves of the list.
    val asks = remember { { SearchState.toRow || !SearchState.inFilters } }
    // Only while the rows ask (takesFocusWhen): with none to have it, it would pull the highlight off a chip much later.
    LaunchedEffect(Nav.focusTick) { kotlinx.coroutines.delay(1500); SearchState.toRow = false }
    KeepInView(state, Nav.focusTick.let { FocusMemory.get(route)?.let { k -> if (k == LIB_TIMES || !known(k)) 0 else keys.indexOf(k).let { if (it <= 0 || times == GameTimes.Ask.None) it else it + 1 } } ?: -1 })
    // The row comes in over the first game, which the list would hold on to: at the top it shows itself.
    LaunchedEffect(times != GameTimes.Ask.None, filter) {
        if (times != GameTimes.Ask.None && FocusMemory.get(route).let { it == null || !known(it) || it == LIB_TIMES || it == rows.value.firstOrNull() }) state.scrollToItem(0)
    }
    val latest = rememberUpdatedState(shown)
    // A new order shows from its top: the list kept its place on the highlighted game (lazy lists hold on to the
    // first item by key, and the highlight kept it in view), so after L1 / R1 the rows around it looked unchanged.
    val top = remember { booleanArrayOf(false) }
    LaunchedEffect(shown) { if (top[0]) { top[0] = false; state.scrollToItem(0) } }

    fun land(g: Game) { SearchState.inFilters = false; SearchState.toRow = true; FocusMemory.remember(route, LIB + g.key); Nav.focusTick++ }
    InterceptButtons(true) { b ->
        val free = Nav.route == Route.Home && !Nav.overlayOpen && FolderPopup.route == null && Layers.top == null
        if (!free || !GroupPaging.free) return@InterceptButtons false
        val list = latest.value
        when (b) {
            // L1 / R1: the order before or after, shown from its top (LibrarySort).
            Button.L1, Button.R1 -> {
                val n = SortOrder.entries.size
                val next = SortOrder.entries[Math.floorMod(Store.settings.sort.ordinal + if (b == Button.R1) 1 else -1, n)]
                val order = Library.sorted(latestKept.value, next).map { it.key }
                Store.updateSettings { it.copy(sort = next) }
                Sounds.page()
                LibrarySort.landing(order, focused()?.key, LibrarySort.rowsShown(state.layoutInfo))?.let { k ->
                    top[0] = true
                    FocusMemory.remember(route, LIB + k); Nav.focusTick++
                }
                true
            }
            // L2 / R2: the letter before or after (by name), else a page.
            Button.L2, Button.R2 -> {
                if (list.isEmpty()) return@InterceptButtons false
                val at = list.indexOfFirst { LIB + it.key == FocusMemory.get(route) }.coerceAtLeast(0)
                val to = if (Store.settings.sort == SortOrder.Name) StageLayout.letterJump(list.map { it.title }, at, if (b == Button.R2) 1 else -1, page = 10)
                else (at + if (b == Button.R2) 10 else -10).coerceIn(0, list.lastIndex)
                list.getOrNull(to)?.let(::land)
                Sounds.move()
                true
            }
            // X: find a game among those shown; A on a result lands on it here.
            Button.X -> {
                if (Store.settings.look.xButton == "swap" || list.isEmpty()) return@InterceptButtons false
                SearchState.find(Tx.s(R.string.home_layout_list), list) { g -> land(g) }
                true
            }
            else -> false
        }
    }

    Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp)) {
        Column(Modifier.weight(1.2f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(start = FocusRoomSide, end = FocusRoomSide, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Tx.p(if (filter.active) R.plurals.home_library_count_of else R.plurals.home_library_count, all.size, all.size, shown.size, all.size),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.overArt(), color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                ButtonHint("L1", "", Palette.Lavender)
                Spacer(Modifier.width(4.dp))
                Text(sort.label, style = MaterialTheme.typography.labelLarge.overArt(), color = Palette.Text, maxLines = 1)
                Spacer(Modifier.width(4.dp))
                ButtonHint("R1", "", Palette.Lavender)
            }
            // Search's own filter chips: a filter set here is set in search too.
            // The chips take the highlight only once Up has reached them: the list has it first.
            SearchFilterRow(all, SearchState.inFilters)
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    if (times == GameTimes.Ask.Offer) TimesNote(times, whole = true, focus = Modifier.takesFocus(route, "lib:clear", true))
                    else if (times == GameTimes.Ask.Running) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TimesNote(times, whole = true)
                        PillButton(Tx.s(R.string.menus_search_filter_clear), Palette.Peach, Modifier.takesFocus(route, "lib:clear", true)) { SearchFilters.clear() }
                    }
                    else EmptyNote(Tx.s(R.string.menus_search_filter_none), Tx.s(R.string.menus_search_filter_clear), Modifier.takesFocus(route, "lib:clear", true)) { SearchFilters.clear() }
                }
            } else Box(Modifier.fillMaxWidth().weight(1f)) {
              val dockRoom = remember { androidx.compose.runtime.mutableIntStateOf(0) }
              LazyColumn(
                Modifier.fillMaxSize().padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { dockRoom.intValue.toDp() }).fadingEdges(state),
                state = state,
                contentPadding = PaddingValues(start = FocusRoomSide, end = FocusRoomSide, top = 10.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (times == GameTimes.Ask.Offer) item(LIB_TIMES) {
                    TimesRow(Modifier.remembersFocus(route, LIB_TIMES, false, known, asks)) {
                        FocusMemory.remember(route, LIB_TIMES); focusedKey.value = LIB_TIMES; GameTimes.highlighted()
                        SearchState.inResults = true; SearchState.inFilters = false; SearchState.toRow = false
                    }
                } else if (times == GameTimes.Ask.Running) item(LIB_TIMES) { TimesNote(times, whole = false) }
                itemsIndexed(shown, key = { _, g -> g.key }) { i, g ->
                    LibraryRow(
                        g, sort, Modifier.remembersFocus(route, LIB + g.key, i == 0, known, asks),
                        onFocus = {
                            FocusMemory.remember(route, LIB + g.key); focusedKey.value = LIB + g.key
                            SearchState.inResults = true; SearchState.inFilters = false; SearchState.toRow = false
                            Selection.follow { Selection.current = Selected.GameItem(g) }
                        },
                    ) { NewWrap.press(ctx, g) }
                }
                item("dock") { DockBar(inList = true) }
            }
            StudioDockAhead(state, dockRoom) }
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp, bottom = HomeCorners.clear(18.dp))) {
            RestedPane(shown, focusedKey)
        }
    }
    // The chips' sheets, while search isn't open (it has its own).
    if (!Nav.search) SearchFilterSheet(views)
}

/** One row: a small cover, the name, a line of facts, and at its end the value the order is by. */
@Composable
private fun LibraryRow(g: Game, sort: SortOrder, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    val m = g.said
    val color = Palette.forName(g.platform.id)
    FocusCard(modifier.fillMaxWidth().height(50.dp * textRoom), glow = color, shape = RoundedCornerShape(14.dp), onFocus = onFocus, entry = true, onClick = onClick) {
        Row(Modifier.fillMaxSize().background(Palette.Card.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))) { GameArt(g, wraps = true) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(nameOf(g) + if (m.favorite) "  ♥" else "", style = MaterialTheme.typography.titleSmall.forNames(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val facts = listOfNotNull(g.platform.shortName, m.year?.toString(), m.genres.firstOrNull()?.let(Collections::tidyGenre))
                val line: @Composable (List<String>) -> Unit = { Text(it.joinParts(), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                // Without room for all of them the last one goes, whole.
                FirstThatFits(Modifier, { line(facts) }, { line(facts.dropLast(1).ifEmpty { facts }) })
            }
            // What was filtered by says more than the order.
            val f = SearchState.filter
            val value = if (f.left != null || f.length != null) GameTimes.words(g, left = f.left != null) else when (sort) {
                SortOrder.Recent -> m.lastPlayed.takeIf { it > 0 }?.let { playedAgo(it) }
                SortOrder.MostPlayed -> m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) }
                SortOrder.Year -> m.year?.toString()
                SortOrder.Rating -> m.rating?.takeIf { it > 0f }?.let { "★ ${"%.1f".format(it * 5)}" }
                SortOrder.MyRating -> g.myRating?.let { "★ ${RatingUi.stars(it)}" }
                SortOrder.System -> g.platform.shortName
                SortOrder.Length -> GameTimes.words(g, left = false)
                SortOrder.Progress -> io.github.zahakj.tandem.data.HowFar.progress(m, pace = Collections.pace())?.let { "${io.github.zahakj.tandem.data.HowFar.percent(it)}%" }
                else -> m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) }
            }
            // The value the order is by, as quiet words at the row's end (not a pill).
            if (value != null) Text(value, Modifier.padding(start = 8.dp, end = 6.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        }
    }
}

/** The card beside the list. */
internal const val LIBRARY_PANE_TAG = "library-pane"

/** Beside the list: the highlighted game's art, its name, facts, story and play stats, on a card that reads over anything. */
@Composable
private fun LibraryPane(g: Game) {
    val t = Themes.live
    val l = remember(t.card, t.text, t.muted) { Legible.of(t, floor = 0.86f) }
    AnimatedContent(g, transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(120)) }, label = "library-pane") { game ->
        val m = game.said
        val present = NewWrap.hides(game)
        CompositionLocalProvider(LocalLegible provides l) {
            Column(Modifier.testTag(LIBRARY_PANE_TAG).fillMaxSize().clip(RoundedCornerShape(Radius.XL)).background(l.surface)) {
                // The art takes a little more of the card and the words the rest, so a short story leaves no gap.
                Box(Modifier.fillMaxWidth().weight(if (oneNarrow) 0.38f else 0.55f), contentAlignment = Alignment.Center) {
                    // Read while the paper comes off, unseen, so it is there as the present makes way.
                    val opening = NewWrap.openingOf(game.key)
                    if (!present || opening != null) HeroArt(game, Modifier.fillMaxSize().graphicsLayer { alpha = if (present) GiftMotion.behind(opening?.ms ?: 0f) else 1f }.heroFade())
                    // The paper comes off this one with its row's, and the game's picture is there as it does.
                    if (present) Box(Modifier.fillMaxHeight(0.74f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))) { WrapOver(game) }
                    if (!present) HeroLogo(game, Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth(0.75f), maxHeight = 56, start = true, textFallback = false)
                }
                Column(Modifier.fillMaxWidth().weight(if (oneNarrow) 0.62f else 0.45f).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(nameOf(game), style = MaterialTheme.typography.titleMedium.forNames().copy(fontWeight = FontWeight.Bold), color = l.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val facts = listOfNotNull(
                        game.platform.shortName, m.year?.toString(), m.developer?.trim()?.ifEmpty { null },
                        m.genres.map(Collections::tidyGenre).distinct().take(2).joinToString(", ").ifEmpty { null },
                        m.players?.trim()?.ifEmpty { null }?.let(::playersLine),
                    )
                    Text(facts.joinParts(), style = MaterialTheme.typography.labelMedium, color = l.accent(Palette.forName(game.platform.id)), maxLines = linesOf(1), overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    val story = storyLine(m.description)
                    val body = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content)
                    // Whole lines; the rest scrolls by itself once the highlight rests, and R3 or a tap reads it all.
                    // On a narrow screen it has a few lines only: they stand still, whole.
                    if (present) Spacer(Modifier.weight(1f))
                    else if (story != null) ClippedStory(story, body, l.text, Modifier.weight(1f), game = game, paused = oneNarrow, quiet = oneNarrow)
                    else Text(Tx.s(R.string.home_spotlight_no_story), Modifier.weight(1f), style = body, color = l.text)
                    val played = listOfNotNull(
                        m.playSeconds.takeIf { it >= 60 }?.let { formatPlayLong(it) },
                        m.lastPlayed.takeIf { it > 0 }?.let { playedAgo(it) },
                    ).ifEmpty { listOf(Tx.s(R.string.home_spotlight_not_played)) }
                    if (!present) Text(played.joinParts(), style = MaterialTheme.typography.labelLarge, color = l.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Where the highlight goes when L1 / R1 change the Library's order (pure, LibrarySortTest). The list shows the new
 * order from its top, so the highlighted game keeps the highlight only when it is among the [rows] that show there;
 * otherwise the first game takes it.
 */
internal object LibrarySort {
    fun landing(order: List<String>, focused: String?, rows: Int): String? =
        focused?.takeIf { it in order.take(rows.coerceAtLeast(1)) } ?: order.firstOrNull()

    /** How many rows the list shows whole now (the dock at its end isn't one). */
    fun rowsShown(info: androidx.compose.foundation.lazy.LazyListLayoutInfo): Int = info.visibleItemsInfo.count {
        it.key != "dock" && it.key != LIB_TIMES && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
    }
}

/**
 * The pane follows the highlight once it rests (as Console's words do), so a held D-pad down the list starts no
 * cross-fade, story or art for every row passed; a single step shows at once.
 */
@Composable
private fun RestedPane(shown: List<Game>, focusedKey: androidx.compose.runtime.State<String?>) {
    fun now(): Game? = shown.firstOrNull { LIB + it.key == focusedKey.value } ?: shown.firstOrNull()
    var rested by remember { mutableStateOf(now()) }
    LaunchedEffect(shown) {
        androidx.compose.runtime.snapshotFlow { now() }.collectLatest { g ->
            if (rested != null && rested?.key != g?.key && Selection.held) delay(Selection.SETTLE_MS)
            rested = g
        }
    }
    rested?.let { LibraryPane(it) }
}
