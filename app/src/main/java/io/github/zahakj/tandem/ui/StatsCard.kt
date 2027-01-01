package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.BarFacts
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes

/** The Journal on the system bar's panel, its head: this week as the Journal says it, and the days played in a row. */
@Composable
internal fun WeekWords(l: Legible) {
    // Read off the main thread soon after the start (JournalHost); until then there is nothing to say.
    val v = StatsData.version
    if (v == 0) return
    val lang = Lang.revision.intValue
    val before = StatsLook.before
    val calendar = Dates.choice
    val scene = remember(v, lang, before, calendar, StatsData.today) { StatsAhead.scene(StatTimes.back(StatSpan.Week, 0, StatsData.today, JournalData.first), null) }
    val streak = remember(v) { BarFacts.streak(StatsData.sessions, StatsData.today, JournalData.zone) }
    if (scene.hills.isEmpty()) return
    Row(Modifier.fillMaxWidth().testTag("journal-card-week"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text(scene.title, color = l.muted, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FitText(scene.figure, LocalTextStyle.current.copy(fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Black), color = l.text, minScale = 0.6f)
            scene.change?.let {
                Text(it, color = if (scene.way > 0) l.accent(Palette.Mint) else l.muted, style = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (streak > 0) Box(Modifier.width(132.dp)) { StatLine(Glyph.Bolt, Tx.p(R.plurals.stats_tile_streak_days, streak), Tx.s(R.string.stats_tile_streak), Palette.Butter, l) }
    }
    Spacer(Modifier.height(14.dp))
}
