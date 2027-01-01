package io.github.zahakj.tandem.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameLength
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.SearchFilter.Chip
import io.github.zahakj.tandem.data.SmartGame
import io.github.zahakj.tandem.data.SmartRule

/*
 * Search's filters: a row of chips above the results (System · Length · Time left · Genre · Year · Rating · Status · Played · Favorites).
 * Up from the results (or Right from the keyboard when there are none) reaches the row; L1 / R1 move along it; A on a
 * chip opens a small sheet of its values (Favorites just turns on and off); "Clear filters" sets them all back.
 * They narrow the typed text's results, and with nothing typed they browse the whole library. Local only.
 */

internal object SearchFilters {
    const val ROUTE = "search:filters"
    const val CLEAR = "f:clear"

    fun key(c: Chip) = "f:${c.name}"

    /**
     * Whether a game was begun and is known to have some time left, so that Time left is offered: as Find's own row last
     * showed, for [entry] and [move]. No state: the Library's row stands behind Find's with an answer of its own, and with
     * one between them each made the other anew, frame after frame.
     */
    var leftKnown = false

    /** The chips' focus keys, in order: Clear last, while anything is set. */
    fun keys(f: SearchFilter, leftKnown: Boolean = this.leftKnown): List<String> = f.chips(leftKnown).map(::key) + listOfNotNull(CLEAR.takeIf { f.active })

    /** The chip of [row] that Up from what was found goes to: the one used last, or the first. */
    fun entry(row: RowFocus): FocusRequester = row.lastRequester ?: row.requester(keys(SearchState.filter).first())

    /** L1 / R1 on the row: the next chip along ([by] mirrored right to left, so L1 is always the one on the left). */
    fun move(by: Int) {
        val keys = keys(SearchState.filter)
        val at = keys.indexOf(FocusMemory.get(ROUTE)).coerceAtLeast(0)
        val next = (at + by * (if (rtlNow) -1 else 1)).coerceIn(0, keys.lastIndex)
        if (next == at) return
        FocusMemory.remember(ROUTE, keys[next])
        Nav.focusTick++
        Sounds.page()
    }

    /** A on a chip: Favorites turns on or off; the others open their sheet. */
    fun press(c: Chip) {
        if (c == Chip.Favorites) {
            SearchState.filter = SearchState.filter.copy(favorites = !SearchState.filter.favorites)
            Sounds.toggle(SearchState.filter.favorites)
        } else SearchState.sheet = c
    }

    fun clear() {
        SearchState.filter = SearchFilter()
        FocusMemory.remember(ROUTE, key(Chip.System))
        Nav.focusTick++
        Sounds.toggle(false)
    }

    fun name(c: Chip): String = Tx.s(
        when (c) {
            Chip.System -> R.string.menus_search_filter_system
            Chip.Length -> R.string.length_name
            Chip.Left -> R.string.length_left
            Chip.Genre -> R.string.menus_search_filter_genre
            Chip.Year -> R.string.menus_search_filter_year
            Chip.Rating -> R.string.menus_search_filter_rating
            Chip.MyRating -> R.string.screens_rating
            Chip.Status -> R.string.menus_search_filter_status
            Chip.Played -> R.string.menus_search_filter_played
            Chip.Favorites -> R.string.grid_smart_favorites
        },
    )

    fun stars(rating: Float): String = (rating * 5 + 0.01f).toInt().let { Tx.p(R.plurals.menus_search_filter_stars, it) }

    fun years(from: Int?, to: Int?): String = "${from ?: ""}–${to ?: ""}"

    fun statusLabel(id: String): String = if (id == SmartRule.STATUS_NONE) Tx.s(R.string.screens_status_no_status) else io.github.zahakj.tandem.data.statusOf(id)?.label ?: Tx.s(R.string.screens_status_unknown)

    fun playedLabel(p: String): String = when (p) {
        SmartRule.PLAYED_YES -> Tx.s(R.string.grid_smart_played_yes)
        SmartRule.PLAYED_NO -> Tx.s(R.string.menus_search_filter_never)
        else -> Tx.s(R.string.menus_search_filter_any)
    }

    /** What a chip shows under its name: the value set, or Any. */
    fun value(f: SearchFilter, c: Chip, systemName: (String) -> String): String = when {
        !f.isSet(c) -> Tx.s(R.string.menus_search_filter_any)
        c == Chip.System -> systemName(f.system!!)
        c == Chip.Length -> GameTimes.label(f.length!!)
        c == Chip.Left -> GameTimes.label(f.left!!)
        c == Chip.Genre -> f.genre!!
        c == Chip.Year -> years(f.yearFrom, f.yearTo)
        c == Chip.Rating -> stars(f.rating!!)
        c == Chip.MyRating -> stars(f.myRating!!)
        c == Chip.Status -> statusLabel(f.status!!)
        c == Chip.Played -> playedLabel(f.played)
        else -> Tx.s(R.string.menus_search_filter_only)
    }
}

/** Asked as the focus is handed back: in a layout kept composed, the chip remembered would take it from the game otherwise. Search has no such rows. */
private val asks = { SearchState.inFilters && (Nav.search || !SearchState.toRow) }

/** The row of chips. [active]: the row holds (or may take) the focus. [row] knows its chips, to be sent to from elsewhere. [find]: Find's own, not the Library's. */
@Composable
internal fun SearchFilterRow(games: List<Game>, active: Boolean, row: RowFocus = rememberRowFocus(), find: Boolean = false) {
    val f = SearchState.filter
    val names = remember(games) { games.associate { it.platform.id to it.platform.name } }
    // Only its answer is followed: every change to any game's details would make the whole line anew.
    val left by remember(games) { androidx.compose.runtime.derivedStateOf { GameTimes.anyLeft(games) } }
    if (find) androidx.compose.runtime.SideEffect { SearchFilters.leftKnown = left }
    val keys = SearchFilters.keys(f, left)
    val target = rememberFocusTarget(SearchFilters.ROUTE, keys)
    // A chip that runs off the end fades out there (more to scroll to) instead of being cut off square.
    val scroll = rememberScrollState()
    if (oneNarrow) { WholeChips(names, left, keys, target, active, scroll, row); return }
    // The line begins at its start wherever the highlighted chip shows there whole, and the highlight is never cut: a chip
    // set or taken off in front of it moves it along, and nothing else scrolls then.
    val mine = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val pad = with(LocalDensity.current) { FocusRoomSide.toPx() }
    val rtl = isRtl
    LaunchedEffect(keys, target, active, scroll.viewportSize) {
        androidx.compose.runtime.withFrameNanos { }
        val c = mine[0]?.takeIf { it.isAttached }
        val line = c?.parentLayoutCoordinates
        val to = if (!active || line == null) 0 else {
            val x = line.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero).x
            val from = if (rtl) line.size.width - x - c.size.width else x
            val end = from + c.size.width + pad * 2
            if (end <= scroll.viewportSize) 0 else if (from < scroll.value) from.toInt() else if (end > scroll.value + scroll.viewportSize) (end - scroll.viewportSize).toInt() else scroll.value
        }
        if (to != scroll.value) if (Themes.still) scroll.scrollTo(to) else scroll.animateScrollTo(to)
    }
    Row(
        Modifier.fillMaxWidth().fadingEdges(scroll, horizontal = true, dpad = false).horizontalScroll(scroll).padding(horizontal = FocusRoomSide, vertical = 6.dp).marksFilters(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { Chips(names, left, target, active, Modifier, row, Modifier.onGloballyPositioned { mine[0] = it }) }
}

private fun Modifier.marksFilters() = onFocusChanged { if (it.hasFocus) { SearchState.inFilters = true; SearchState.inResults = true } }

/**
 * The same on a narrow screen: as many whole chips as there is room for, all as wide, and the line moves by whole
 * chips with the highlight; an arrow in the margin says there are more on that side.
 */
@Composable
private fun WholeChips(names: Map<String, String>, left: Boolean, keys: List<String>, target: String?, active: Boolean, scroll: ScrollState, row: RowFocus) {
    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds()) {
        // As far apart as the margin is wide, so the next one never shows in it.
        val gap = FocusRoomSide
        val room = maxWidth - FocusRoomSide * 2
        val n = ((room + gap) / (92.dp * textRoom + gap)).toInt().coerceAtLeast(1)
        val wide = (room - gap * (n - 1)) / n
        val step = with(LocalDensity.current) { (wide + gap).toPx() }
        val at = keys.indexOf(target).coerceAtLeast(0)
        LaunchedEffect(at, step, active) {
            val first = Math.round(scroll.value / step)
            val to = if (!active) 0 else if (at < first) at else if (at >= first + n) at - n + 1 else first
            val px = Math.round(to * step)
            if (Themes.still) scroll.scrollTo(px) else scroll.animateScrollTo(px)
        }
        NoAutoScrolling {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = FocusRoomSide, vertical = 6.dp).marksFilters(),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) { Chips(names, left, target, active, Modifier.width(wide), row) }
        }
        val arrow = MaterialTheme.typography.titleMedium
        if (scroll.canScrollBackward) Text(if (isRtl) "›" else "‹", Modifier.align(Alignment.CenterStart).padding(start = 3.dp), style = arrow, color = Palette.Muted)
        if (scroll.canScrollForward) Text(endChevron, Modifier.align(Alignment.CenterEnd).padding(end = 3.dp), style = arrow, color = Palette.Muted)
    }
}

@Composable
private fun Chips(names: Map<String, String>, left: Boolean, target: String?, active: Boolean, size: Modifier, row: RowFocus, at: Modifier = Modifier) {
    val f = SearchState.filter
    for (c in f.chips(left)) androidx.compose.runtime.key(c) {
        val k = SearchFilters.key(c)
        val on = f.isSet(c)
        FilterChip(
            SearchFilters.name(c), SearchFilters.value(f, c) { names[it] ?: it }, on, if (on) Palette.Butter else Palette.Sky,
            size.then(if (k == target) at else Modifier).rowItem(row, k).takesFocus(SearchFilters.ROUTE, k, active && target == k, asks),
            onFocus = { FocusMemory.remember(SearchFilters.ROUTE, k) },
        ) { SearchFilters.press(c) }
    }
    if (f.active) FilterChip(
        Tx.s(R.string.menus_search_filter_clear), Tx.p(R.plurals.menus_search_filter_set, f.count), false, Palette.Peach,
        size.then(if (target == SearchFilters.CLEAR) at else Modifier).rowItem(row, SearchFilters.CLEAR).takesFocus(SearchFilters.ROUTE, SearchFilters.CLEAR, active && target == SearchFilters.CLEAR, asks),
        onFocus = { FocusMemory.remember(SearchFilters.ROUTE, SearchFilters.CLEAR) },
    ) { SearchFilters.clear() }
}

@Composable
private fun FilterChip(name: String, value: String, on: Boolean, color: Color, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    FocusCard(modifier.height(48.dp * textRoom).widthIn(min = 92.dp, max = 220.dp), glow = color, shape = RoundedCornerShape(14.dp), lifts = false, onFocus = onFocus, onClick = onClick) {
        // The tint is the whole chip's, also where the name is shorter than the chip.
        Box(Modifier.matchParentSize().background(color.copy(alpha = if (on) 0.22f else 0.06f)))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
            Text(name, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, color = if (on) color else Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The sheet of one chip's values (A on the chip): Any first, then what the library has. A picks and closes. */
@Composable
internal fun SearchFilterSheet(views: List<Pair<Game, SmartGame>>) {
    val chip = SearchState.sheet
    val shown = rememberLatest(chip)
    val f = SearchState.filter
    val any = Tx.s(R.string.menus_search_filter_any)
    // Options as text keys ("" for Any), so one popup type serves every chip.
    val options: List<PickOption<String>> = remember(shown, views, f, io.github.zahakj.tandem.Lang.revision.intValue) {
        val c = shown ?: return@remember emptyList()
        val list = when (c) {
            Chip.System -> views.map { it.first.platform }.distinctBy { it.id }.sortedBy { it.name.lowercase() }.map { PickOption(it.id, it.name) }
            Chip.Length, Chip.Left -> GameLength.STEPS.map { PickOption(it, GameTimes.label(it), GameTimes.detail(it)) }
            // One per bucket (Genres.kt): "Platform" and "Platformers" are one choice, "RPG & Strategy" counts for both.
            Chip.Genre -> io.github.zahakj.tandem.data.Genres.choices(views.flatMap { it.second.genres }).map { PickOption(it, it) }
            Chip.Year -> SearchFilter.decades(views.mapNotNull { it.second.year }).map { PickOption("$it", SearchFilters.years(it, it + 9)) }
            Chip.Rating, Chip.MyRating -> SearchFilter.RATINGS.map { PickOption("$it", SearchFilters.stars(it)) }
            Chip.Status -> (io.github.zahakj.tandem.data.everyStatus().map { it.id } + SmartRule.STATUS_NONE).map { PickOption(it, SearchFilters.statusLabel(it)) }
            Chip.Played -> listOf(SmartRule.PLAYED_YES, SmartRule.PLAYED_NO).map { PickOption(it, SearchFilters.playedLabel(it)) }
            Chip.Favorites -> emptyList()
        }
        listOf(PickOption("", any)) + list
    }
    val selected = when (shown) {
        Chip.System -> f.system
        Chip.Length -> f.length
        Chip.Left -> f.left
        Chip.Genre -> f.genre
        Chip.Year -> f.yearFrom?.toString()
        Chip.Rating -> f.rating?.toString()
        Chip.MyRating -> f.myRating?.toString()
        Chip.Status -> f.status
        Chip.Played -> f.played.takeIf { it != SmartRule.PLAYED_ANY }
        else -> null
    } ?: ""
    ChoicePopup(
        chip != null, shown?.let(SearchFilters::name).orEmpty(), null, options, selected, Palette.Butter, "search:sheet",
        onClose = { SearchState.sheet = null; Nav.focusTick++ },
    ) { v ->
        val c = shown ?: return@ChoicePopup
        val now = SearchState.filter
        SearchState.filter = if (v.isEmpty()) now.cleared(c) else when (c) {
            Chip.System -> now.copy(system = v)
            Chip.Length -> now.copy(length = v)
            Chip.Left -> now.copy(left = v)
            Chip.Genre -> now.copy(genre = v)
            Chip.Year -> v.toInt().let { now.copy(yearFrom = it, yearTo = it + 9) }
            Chip.Rating -> now.copy(rating = v.toFloat())
            Chip.MyRating -> now.copy(myRating = v.toFloat())
            Chip.Status -> now.copy(status = v)
            Chip.Played -> now.copy(played = v)
            Chip.Favorites -> now
        }
    }
}
