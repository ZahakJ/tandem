package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.everyStatus
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.everPlayed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a game on a status shelf says under it: progress, when it was finished, or how long it has waited. */
internal fun shelfCaption(g: Game, s: GameStatus): String {
    val m = g.meta
    return when (s) {
        GameStatus.Playing -> playProgress(m) ?: Tx.s(R.string.stats_library_just_started)
        GameStatus.Finished, GameStatus.Completed ->
            (if (m.playStatus == GameStatus.Completed) "★ " else "✓ ") + (m.finishedAt.takeIf { it > 0 }?.let { ago(it) } ?: m.playStatus?.label.orEmpty())
        GameStatus.Backlog -> m.timeToBeat?.main?.takeIf { it > 0 }?.let { "~" + formatPlayLong(StatsText.roughly(it.toLong(), down = false)) } ?: waited(m.statusAt)
        GameStatus.Shelved, GameStatus.Endless -> if (m.playSeconds >= 60) formatPlayLong(m.playSeconds) else s.label
    }
}

/** "3 days ago", "2 months ago". */
private fun ago(time: Long): String {
    if (time <= 0) return ""
    // Days of the calendar, as everywhere a page says when: yesterday is yesterday, whatever the hour.
    val days = PlayFacts.daysSince(time).toLong()
    return when {
        days < 1 -> Tx.s(R.string.stats_ago_today)
        days < 2 -> Tx.s(R.string.stats_ago_yesterday)
        days < 31 -> Tx.p(R.plurals.stats_ago_days, days.toInt())
        days < 365 -> Tx.p(R.plurals.stats_ago_months, (days / 30).toInt())
        else -> Tx.p(R.plurals.stats_ago_years, (days / 365).toInt())
    }
}

/** How long a backlog game has waited: "waiting 3 days", "waiting 2 months". */
private fun waited(time: Long): String {
    if (time <= 0) return Tx.s(R.string.stats_waiting)
    // Days of the calendar, as everywhere a page says when: yesterday is yesterday, whatever the hour.
    val days = PlayFacts.daysSince(time).toLong()
    return when {
        days < 1 -> Tx.s(R.string.stats_waiting_today)
        days < 2 -> Tx.s(R.string.stats_waiting_yesterday)
        days < 31 -> Tx.p(R.plurals.stats_waiting_days, days.toInt())
        days < 365 -> Tx.p(R.plurals.stats_waiting_months, (days / 30).toInt())
        else -> Tx.p(R.plurals.stats_waiting_years, (days / 365).toInt())
    }
}

/**
 * Sorting played games that have no status yet, one at a time: the most played first, its cover big and a row of
 * statuses beside it. A on a status sets it and brings the next game; Skip leaves it be; B stops.
 */
object StatusSorter {
    /** The games still to sort this time, by key; null while closed. */
    var queue by androidx.compose.runtime.mutableStateOf<List<String>?>(null)
    var done by androidx.compose.runtime.mutableIntStateOf(0)

    fun open() {
        val keys = Collections.visibleGames().filter { Privacy.canShow(it) && it.meta.status == null && it.meta.everPlayed }
            .sortedByDescending { it.meta.playSeconds }.map { it.key }
        if (keys.isEmpty()) { Toasts.show(Tx.s(R.string.stats_sorter_none)); return }
        done = 0
        FocusMemory.forget(ROUTE)
        queue = keys
    }

    fun close() { queue = null; Nav.focusTick++ }

    /** Moves on past the current game. */
    fun next() {
        val q = queue ?: return
        done++
        if (q.size <= 1) { close(); Toasts.show(Tx.p(R.plurals.stats_sorter_done, done)) } else queue = q.drop(1)
    }

    const val ROUTE = "statussorter"
}

@Composable
fun StatusSorterPopup() {
    val q = StatusSorter.queue
    val shown = rememberLatest(q)
    PanelGuard(q != null)
    InterceptButtons(q != null && TextEntry.request == null) { true }
    OverlayPanel(q != null, onClose = { StatusSorter.close() }) {
        val keys = shown ?: return@OverlayPanel
        val g = remember(keys.firstOrNull(), io.github.zahakj.tandem.Libraries.all) { keys.firstOrNull()?.let { io.github.zahakj.tandem.Libraries.byKey(it) } }
        if (g == null) { androidx.compose.runtime.LaunchedEffect(keys) { StatusSorter.next() }; return@OverlayPanel }
        val route = StatusSorter.ROUTE
        val statuses = everyStatus()
        val choices = statuses.map { it.id } + "skip"
        val target = rememberFocusTarget(route, choices)
        PanelSurface(Modifier.width(720.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Tx.s(R.string.stats_sorter_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                ButtonHint("A", Tx.s(R.string.stats_sorter_set), Palette.Mint)
                Spacer(Modifier.width(12.dp))
                ButtonHint("B", Tx.s(R.string.stats_sorter_stop), Palette.Lavender)
                Spacer(Modifier.width(12.dp))
                Pill(Tx.s(R.string.stats_sorter_progress, StatusSorter.done + 1, StatusSorter.done + keys.size), Palette.Sky)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                androidx.compose.animation.AnimatedContent(g, label = "sorter-game") { game ->
                    Column(Modifier.width(180.dp)) {
                        Box(Modifier.size(180.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))) { GameArt(game) }
                        Spacer(Modifier.height(8.dp))
                        Text(game.title, style = MaterialTheme.typography.titleMedium.forNames(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(game.platform.shortName, playProgress(game.meta)).joinParts(),
                            style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // The built-in ones fit; with the player's own the list scrolls over Skip.
                    val scroll = androidx.compose.foundation.rememberScrollState()
                    // Spaced so that the last row in view is half a row, which says there are more.
                    val more = statuses.size > GameStatus.entries.size
                    PaddedScrolling(12.dp) { Column(
                        Modifier.heightIn(max = 252.dp).fadingEdges(scroll).verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(if (more) 8.dp else 4.dp),
                    ) { for (s in statuses) {
                        FocusCard(
                            Modifier.fillMaxWidth().height(36.dp).takesFocus(route, s.id, s.id == target), glow = s.color,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                            onFocus = { FocusMemory.remember(route, s.id) },
                            onClick = { StatusUi.set(g, s); StatusSorter.next() },
                        ) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))) { StatusMarkArt(s) }
                                Spacer(Modifier.width(10.dp))
                                Text(s.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text((s as? GameStatus)?.blurb.orEmpty(), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
                            }
                        }
                    } } }
                    FocusCard(
                        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(34.dp).takesFocus(route, "skip", target == "skip"), glow = Palette.Lavender,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        onFocus = { FocusMemory.remember(route, "skip") }, onClick = { StatusSorter.next() },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(Tx.s(R.string.stats_sorter_skip), style = MaterialTheme.typography.titleSmall, color = Palette.Lavender) }
                    }
                }
            }
        }
    }
}
