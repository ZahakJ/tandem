package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameLength
import io.github.zahakj.tandem.data.HowFar
import io.github.zahakj.tandem.data.MetaType
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeMode
import io.github.zahakj.tandem.data.ScrapeRun
import io.github.zahakj.tandem.data.ScrapeScope
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.SmartGame

/*
 * How long games take, where they are looked for: the words of the steps (data/GameLength.kt), a game's own time beside
 * it, and what stands there while no time is known: where times come from, and one button that gets them for all games.
 * They come from the sources that are on (HowLongToBeat, IGDB); with none on, the button opens HowLongToBeat's card,
 * which says what is sent, and the times are fetched once the player has turned it on there. Never by itself.
 */

internal object GameTimes {
    /** The button's focus key. */
    const val KEY = "times"

    enum class Ask { None, Offer, Running }

    /** The card is open for the times: they are fetched when it closes with the source on. */
    private var wanted = false

    /** The sources that are on and give times. */
    private fun sources(): List<ScrapeSource> = ScrapeConfig.settings.active.filter { MetaType.TimeToBeat in it.details }

    /** The names of where the times come from, or would. */
    fun from(): String = Tx.list(sources().ifEmpty { listOf(ScrapeSource.Hltb) }.map { it.label })

    /** The run that gets the times, while it goes. */
    fun run(): ScrapeRun? = Scraper.run?.takeIf { !it.finished && it.options.types == setOf(MetaType.TimeToBeat) }

    /** [run] gets times and nothing else. */
    fun only(run: ScrapeRun): Boolean = run.options.kinds.isEmpty() && run.options.types == setOf(MetaType.TimeToBeat)

    /** The button has the highlight: the other screen says where the times come from. */
    fun highlighted() {
        io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.Setting(Tx.s(R.string.length_get), Tx.s(R.string.length_name), Tx.s(R.string.length_from, from()), Palette.Mint, Tx.s(R.string.common_choose))
    }

    fun get() {
        if (sources().isEmpty()) { wanted = true; ArtSetup.open(ScrapeSource.Hltb) } else start()
    }

    /** A source's card was closed. */
    fun cardClosed() {
        if (!wanted) return
        wanted = false
        if (sources().isNotEmpty()) start()
    }

    private fun start() {
        val o = Scraper.options(ScrapeMode.Missing).copy(kinds = emptySet(), metadata = true, details = setOf(MetaType.TimeToBeat), sources = sources())
        if (Scraper.start(ScrapeScope.All, o)) Sounds.confirm() else Toasts.show(Tx.s(R.string.scrape_cant_start))
    }

    /** Whether [f] or the [text] typed (as search prepares it) is about a length. */
    fun asked(f: SearchFilter, text: String): Boolean = f.length != null || f.left != null || GameLength.typed(text) != null

    /** Whether any of [games] was begun and has a time left that is known. */
    fun anyLeft(games: List<Game>): Boolean {
        val pace = io.github.zahakj.tandem.Collections.pace()
        return games.any { io.github.zahakj.tandem.Collections.underWay(it.meta) && HowFar.left(it.meta, pace) != null }
    }

    /** What to say about the times where [f] and [text] look through [games]: all is well, an offer to get them, or that they are coming. */
    fun ask(f: SearchFilter, text: String, games: List<SmartGame>): Ask = when {
        !asked(f, text) -> Ask.None
        run() != null -> Ask.Running
        games.none { it.length == null } -> Ask.None
        games.none { it.length != null } || f.length == GameLength.UNKNOWN || f.left == GameLength.UNKNOWN -> Ask.Offer
        else -> Ask.None
    }

    /** "About 8 hours" beside [g], or "About 3 hours left" where that was asked; null when it isn't known, or [g] is a present. */
    fun words(g: Game, left: Boolean): String? =
        if (left) HowFar.left(g.said, io.github.zahakj.tandem.Collections.pace())?.let(HowFar::aboutLeft) else HowFar.usual(g.said)?.let(HowFar::about)

    /** Who gave the times [games] have: "HowLongToBeat"; "" for none. */
    fun sources(games: List<Game>): String = Tx.list(games.mapNotNull { it.meta.timeToBeat?.source }.distinct())

    fun label(choice: String): String = when (choice) {
        "" -> Tx.s(R.string.menus_search_filter_any)
        GameLength.EVENING -> Tx.s(R.string.length_evening)
        GameLength.WEEKEND -> Tx.s(R.string.length_weekend)
        GameLength.WEEKS -> Tx.s(R.string.length_weeks)
        GameLength.LONG -> Tx.s(R.string.length_long)
        else -> GameLength.hours(choice)?.let { Tx.p(R.plurals.length_up_to, it) } ?: Tx.s(R.string.length_unknown)
    }

    /** The hours a step means. */
    fun detail(choice: String): String = when (choice) {
        GameLength.LONG -> Tx.p(R.plurals.length_over, GameLength.HOURS.getValue(GameLength.WEEKS))
        else -> GameLength.hours(choice)?.let { Tx.p(R.plurals.length_up_to, it) } ?: Tx.s(R.string.length_unknown_detail)
    }
}

/** How many there are, and where their times come from ([source]; "" says nothing): never cut, the count goes first where there is no room for both. */
@Composable
internal fun CountAndSource(source: String, count: @Composable () -> Unit) {
    if (source.isEmpty()) { count(); return }
    val by: @Composable (String) -> Unit = { Text(it, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val both: @Composable (String) -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { count(); by(it) } }
    val whole = Tx.s(R.string.length_by, source)
    FirstThatFits(Modifier, { both(whole) }, { both(source) }, { by(whole) }, { by(source) })
}

/** The same offer as a row of a list: "Get the times", and where they come from. */
@Composable
internal fun TimesRow(modifier: Modifier, onFocus: () -> Unit) {
    FocusCard(modifier.fillMaxWidth().height(50.dp * textRoom), glow = Palette.Mint, shape = RoundedCornerShape(14.dp), onFocus = onFocus, onClick = { GameTimes.get() }) {
        Row(Modifier.fillMaxSize().background(Palette.Card.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Tx.s(R.string.length_get), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Tx.s(R.string.length_from, GameTimes.from()), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Said over the games, or in their place ([whole]) when there are none: that no time is known yet, with the button that gets them ([focus]), or how far that has got. */
@Composable
internal fun TimesNote(ask: GameTimes.Ask, whole: Boolean, modifier: Modifier = Modifier, focus: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val run = GameTimes.run()
        if (whole) Pip(64.dp, mood = if (ask == GameTimes.Ask.Running) 1 else 0)
        if (ask == GameTimes.Ask.Running && run != null) {
            Text(Tx.s(R.string.length_getting, run.done, run.total), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2)
            ProgressBar(if (run.total > 0) run.done / run.total.toFloat() else 0f, Modifier.widthIn(max = 320.dp).padding(vertical = 2.dp))
            Text(run.eta?.let { etaWords(it) } ?: Tx.s(R.string.length_wait), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
        } else if (ask == GameTimes.Ask.Offer) {
            if (whole) {
                Text(Tx.s(R.string.length_none), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2)
                Text(Tx.s(R.string.length_from, GameTimes.from()), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2)
                Spacer(Modifier.height(4.dp))
            }
            PillButton(Tx.s(R.string.length_get), Palette.Mint, focus) { GameTimes.get() }
        }
    }
}
