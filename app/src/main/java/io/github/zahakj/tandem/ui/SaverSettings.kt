package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.SaverRule
import io.github.zahakj.tandem.Screensaver
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The screensaver's rows: a switch, off until somebody wants it, and under it, only while it is on, which one, when it
 * starts and when the screen goes dark after it.
 */
@Composable
internal fun saverRows(): List<SettingRow> {
    val s = HomeStore.settings
    val on = s.screensaverMinutes > 0
    val names = listOf(
        Saver.Covers.id to Tx.s(R.string.home_saver_covers), Saver.Art.id to Tx.s(R.string.home_saver_art), Saver.Lake.id to Tx.s(R.string.home_saver_lake),
        Saver.Wall.id to Tx.s(R.string.home_saver_wall), Saver.Clock.id to Tx.s(R.string.home_saver_clock), Saver.SHUFFLE to Tx.s(R.string.home_saver_shuffle),
        SaverRule.DARK to Tx.s(R.string.home_saver_dark),
    )
    fun after(n: Int) = Tx.p(R.plurals.home_play_screensaver_after, n)
    fun steps(all: List<Int>, now: Int) = (if (now in all) all else (all + now).sorted()).map { it.toString() to after(it) }
    val words = "screen saver idle sleep burn in dark off battery oled"
    val rows = mutableListOf(
        toggle(
            Tx.s(R.string.home_play_screensaver), Glyph.Screensaver, Palette.Lavender, Tx.s(R.string.home_play_screensaver_help), on,
            look = { v -> if (v) SaverStill(s.saver) else SaverPicture(null) }, en = "Screensaver",
        ) { v -> HomeStore.updateSettings { if (v) it.copy(screensaverMinutes = it.saverMinutesOn) else it.copy(screensaverMinutes = 0, saverMinutesOn = it.screensaverMinutes.takeIf { m -> m > 0 } ?: it.saverMinutesOn) } }
            .copy(keywords = words),
    )
    if (!on) return rows
    val style = choice(
        Tx.s(R.string.home_saver_style), Glyph.Covers, Palette.Lavender, options = names, current = s.saver, look = { SaverPicture(it) }, en = "Screensaver style",
    ) { v -> HomeStore.updateSettings { it.copy(saver = v) } }
    lateinit var row: SettingRow
    // Chosen on its cards it plays at once, to see it as it will be; any button comes back here. The dark screen is only
    // chosen: both screens going black would look like Tandem had stopped.
    row = style.copy(
        keywords = words + " clock covers art lake lantern wall shuffle random",
        pick = { v -> HomeStore.updateSettings { it.copy(saver = v) }; if (v != SaverRule.DARK) Screensaver.startSoon() },
        pickAgain = true, onClick = { ChoicePicker.open(row) },
    )
    rows += row
    rows += choice(
        Tx.s(R.string.home_saver_starts), Glyph.Clock, Palette.Lavender, options = steps(SaverRule.STARTS, s.screensaverMinutes), current = s.screensaverMinutes.toString(), en = "Screensaver starts",
    ) { v -> HomeStore.updateSettings { it.copy(screensaverMinutes = v.toInt(), saverMinutesOn = v.toInt()) } }.copy(keywords = words)
    if (s.saver != SaverRule.DARK) rows += choice(
        Tx.s(R.string.home_saver_ends), Glyph.Screensaver, Palette.Lavender, options = steps(SaverRule.RUNS, s.saverRun), current = s.saverRun.toString(), en = "Screensaver goes dark",
    ) { v -> HomeStore.updateSettings { it.copy(saverRun = v.toInt()) } }.copy(keywords = words)
    return rows
}

/** The choice [id] small and moving, with the player's own games; the home as it is for null, black for a dark screen. */
@Composable
internal fun SaverPicture(id: String?) {
    // The same games for every card, in one order, so they can be told apart by what they do with them.
    val all = Collections.visibleGames()
    val games by produceState<List<SaverGame>?>(null, all.size) { value = withContext(Dispatchers.IO) { SaverRun.pick(all.sortedBy { it.key.hashCode() }, 24, mixed = false) } }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val g = games
        when {
            id == null -> MiniScreen { t, u -> for (r in 0 until 2) for (c in 0 until 4) { val w = size.width * 0.17f; miniTile(t, size.width * 0.09f + c * w * 1.25f, 20 * u + r * w * 1.25f, w, w, r * 4 + c, w * 0.22f) } }
            id == SaverRule.DARK || g == null -> Unit
            id == Saver.SHUFFLE -> Column(Modifier.fillMaxSize()) {
                for (pair in listOf(listOf(Saver.Lake, Saver.Art), listOf(Saver.Wall, Saver.Clock))) Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (s in pair) Box(Modifier.weight(1f).fillMaxHeight()) { SmallSaver(s, g, fps = 10) }
                }
            }
            else -> SmallSaver(Saver.of(id) ?: Saver.Covers, g, fps = 20)
        }
    }
}

@Composable
private fun SmallSaver(saver: Saver, games: List<SaverGame>, fps: Int) {
    val fits = Saver.toShow(saver.id, games.count { it.cover != null }, games.count { it.art != null }, null, kotlin.random.Random.Default) == saver
    if (!fits) {
        // A library with too few pictures yet: its sign.
        GlyphIcon(when (saver) { Saver.Art -> Glyph.Image; Saver.Wall -> Glyph.Tiles; else -> Glyph.Covers }, Palette.Lavender, Modifier.fillMaxSize(0.4f))
        return
    }
    val run = remember(saver, games) { SaverRun(saver, games, head = 12_000L) }
    CompositionLocalProvider(LocalSaverSample provides true) { SaverStage(run, bottom = false, alone = true, fps = fps) }
}
