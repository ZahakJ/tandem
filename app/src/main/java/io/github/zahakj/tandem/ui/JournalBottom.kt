package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.PanelFacts
import io.github.zahakj.tandem.data.PlaySession
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** What the Journal has highlighted, for the other screen. */
sealed interface JournalEntry {
    /** One play session. */
    data class Session(val s: PlaySession, val game: Game) : JournalEntry

    /** A game, with everything played of it. */
    data class Of(val game: Game, val seconds: Long, val sessions: Int) : JournalEntry

    /** One of the lists, whole: its chip is highlighted. [games] the most played first. */
    data class All(val title: String, val seconds: Long, val sessions: Int, val games: List<Game>) : JournalEntry
}

/** What the other screen shows for the Journal. */
object JournalBottom {
    val active: Boolean get() = Nav.route == Route.Tool("journal")
    var entry by mutableStateOf<JournalEntry?>(null)
}

/** The Journal on the other screen: the highlighted entry as a page of its own, its notes whole. */
@Composable
fun JournalBottomView(entry: JournalEntry?) {
    AnimatedContent(entry, Modifier.fillMaxSize(), label = "journal-entry", transitionSpec = { if (PageAlong.brings) EnterTransition.None togetherWith ExitTransition.None else Motion.turn() }) { e ->
        Box(Modifier.fillMaxSize().clearOfNowPlaying().padding(horizontal = 18.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            LegibleSurface(Modifier.widthIn(max = 640.dp).fillMaxWidth(), RoundedCornerShape(26.dp), padding = 18.dp) { l ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (e) {
                        is JournalEntry.Session -> SessionPage(e, l)
                        is JournalEntry.Of -> GamePage(e, l)
                        is JournalEntry.All -> AllPage(e, l)
                        null -> {
                            val app = BuiltInApps.byId("journal")!!
                            Head(app.title, app.blurb, l) { TandemIconTile(app.icon, app.color) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Head(title: String, line: String, l: Legible, art: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(18.dp))) { art() }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall.forNames(), color = l.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = l.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ColumnScope.SessionPage(e: JournalEntry.Session, l: Legible) {
    val notes = ExtrasStore.notes
    val zone = ZoneId.systemDefault()
    val spans = remember(e.s, zone) { PanelFacts.daySpans(listOf(e.s), Instant.ofEpochMilli(e.s.s).atZone(zone).toLocalDate(), zone) }
    Head(e.game.title, e.game.platform.name, l) { GameArt(e.game) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            listOf(dayLabel(e.s.s), Tx.time(Date(e.s.s))).joinParts(), Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = l.accent(Palette.Butter), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(10.dp))
        Text(formatPlayLong(e.s.d), style = MaterialTheme.typography.titleMedium, color = l.text, maxLines = 1)
    }
    DayRibbon(spans, null, l)
    MyStars(e.game, l)
    notes.sessions["${e.s.k}@${e.s.s}"]?.trim()?.ifEmpty { null }?.let { Note(Tx.s(R.string.apps_journal_note), it, l) }
    notes.games[e.game.key]?.trim()?.ifEmpty { null }?.let { Note(Tx.s(R.string.apps_journal_game_note), it, l, Modifier.weight(1f, fill = false)) }
}

@Composable
private fun ColumnScope.GamePage(e: JournalEntry.Of, l: Legible) {
    Head(e.game.title, Tx.p(R.plurals.apps_journal_game_sessions, e.sessions, e.sessions, e.game.platform.name), l) { GameArt(e.game) }
    Text(Tx.s(R.string.apps_journal_logged, formatPlayLong(e.seconds)), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = l.accent(Palette.Butter), maxLines = 1, overflow = TextOverflow.Ellipsis)
    MyStars(e.game, l)
    ExtrasStore.notes.games[e.game.key]?.trim()?.ifEmpty { null }?.let { Note(Tx.s(R.string.apps_journal_game_note), it, l, Modifier.weight(1f, fill = false)) }
}

@Composable
private fun ColumnScope.AllPage(e: JournalEntry.All, l: Legible) {
    val app = BuiltInApps.byId("journal")!!
    Head(e.title, Tx.p(R.plurals.apps_journal_game_sessions, e.sessions, e.sessions, Tx.p(R.plurals.home_games_count, e.games.size)), l) { TandemIconTile(app.icon, app.color) }
    Text(Tx.s(R.string.apps_journal_logged, formatPlayLong(e.seconds)), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = l.accent(Palette.Butter), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (e.games.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (g in e.games.take(5)) Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))) { GameArt(g) }
    }
}

/** The player's rating of [g] above the notes; nothing for a game not rated. */
@Composable
private fun MyStars(g: io.github.zahakj.tandem.Game, l: Legible) {
    val mine = g.myRating ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(Tx.s(R.string.screens_rating), style = MaterialTheme.typography.labelLarge, color = l.muted, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Stars(mine, 24.dp)
    }
}

/** A note, whole: what the list has room for one line of. */
@Composable
private fun Note(label: String, text: String, l: Legible, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(l.text.copy(alpha = 0.06f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = l.muted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), color = l.text, overflow = TextOverflow.Ellipsis)
    }
}
