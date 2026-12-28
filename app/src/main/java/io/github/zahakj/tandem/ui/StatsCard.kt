package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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

/**
 * Stats on the system bar's panel: the very week Stats opens on, in its words and its picture (the layout the player
 * chose), and the game played most. Empty, the week says so and the last one stands behind it. Tapped, it opens Stats.
 */
@Composable
internal fun StatsCard(l: Legible, ctx: Context, wide: Boolean) {
    // Read off the main thread soon after the start (StatsHost); until then there is nothing to say.
    val v = StatsData.version
    if (v == 0) return
    if (StatsData.mounts.days.isEmpty()) { PanelEmpty(Tx.s(R.string.bar_journal_none), l); return }
    val lang = Lang.revision.intValue
    val before = StatsLook.before
    val calendar = Dates.choice
    val scene = remember(v, lang, before, calendar, StatsData.today) { StatsAhead.scene(StatTimes.back(StatSpan.Week, 0, StatsData.today, JournalData.first), null) }
    val streak = remember(v) { BarFacts.streak(StatsData.sessions, StatsData.today, JournalData.zone) }
    val inks = inksOf(scene)
    val arts = rememberArts(remember(scene, StatsLook.id) { pictured(scene) })
    val top = scene.hills.firstOrNull { it.game != null }
    if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.width(184.dp).fillMaxHeight()) {
            CardWords(scene, l)
            if (streak > 0) { Spacer(Modifier.height(12.dp)); CardStreak(streak, l) }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            CardPicture(scene, inks, arts, ctx, Modifier.fillMaxWidth().weight(1f))
            top?.let { Spacer(Modifier.height(10.dp)); TopGame(it.game!! to it.amount, l, ctx) }
        }
    } else Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) { CardWords(scene, l) }
            if (streak > 0) Box(Modifier.width(132.dp)) { CardStreak(streak, l) }
        }
        Spacer(Modifier.height(12.dp))
        CardPicture(scene, inks, arts, ctx, Modifier.fillMaxWidth().weight(1f))
        top?.let { Spacer(Modifier.height(10.dp)); TopGame(it.game!! to it.amount, l, ctx) }
    }
}

/** The week's name, how much was played, and that against the week before; or that nothing was played yet. */
@Composable
private fun CardWords(scene: StatView, l: Legible) {
    val small = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
    val empty = scene.hills.isEmpty()
    if (!empty) Text(scene.title, color = l.muted, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (empty) Text(scene.none, Modifier.testTag("stats-card-none"), color = l.text, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, maxLines = 3, style = balanced())
    else FitText(scene.figure, LocalTextStyle.current.copy(fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Black), Modifier.testTag("stats-card-figure"), color = l.text, minScale = 0.6f)
    val under = if (empty) scene.before else scene.change
    if (under != null) Text(under, color = if (!empty && scene.way > 0) l.accent(Palette.Mint) else l.muted, style = small, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun CardStreak(days: Int, l: Legible) =
    StatLine(Glyph.Bolt, Tx.p(R.plurals.stats_tile_streak_days, days), Tx.s(R.string.stats_tile_streak), Palette.Butter, l)

/** The week as Stats draws it, still. The whole of it is one place to press. */
@Composable
private fun CardPicture(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>, ctx: Context, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).testTag("stats-card")) {
        StatsSky(leadOf(scene, inks), Modifier.fillMaxSize(), side = false, bare = { _, _ -> true })
        StatsPicture(scene, inks, arts, small = true, CardLand, Modifier.fillMaxSize().padding(horizontal = 12.dp), sheet = true)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { openTool(ctx, "stats") } })
    }
}

private val CardLand = Land(12.dp, 12.dp, 0.dp, 30.dp)
