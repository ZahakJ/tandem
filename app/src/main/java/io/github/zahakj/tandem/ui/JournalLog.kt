package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.LogBar
import io.github.zahakj.tandem.data.LogGame
import io.github.zahakj.tandem.data.LogOrder
import io.github.zahakj.tandem.data.PlayLog
import io.github.zahakj.tandem.data.PlayStory
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.Store
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import java.time.format.TextStyle as Named

/*
 * The Journal's layout Play log. The big screen has the time of a day, a week, a month or a year as bars, each game in its
 * color; the other one has the games as icons, in the order X chooses. On an icon the bars keep only that game's color and
 * its numbers stand over them: its time, how often and on average in what is in view, first and last ever. All time has no
 * bars, only the numbers on the game's art. data/PlayLog.kt adds it all up, JournalUi.kt has the buttons.
 */

/** Further than the Journal's own spans: one day by its hours, and all time. */
internal enum class LogFar { Day, All }

/** What the log shows now, worked out once for each thing it can show. */
internal class LogView(val bars: List<LogBar>, games: List<LogGame>) {
    val items: List<DayItem> = games.map { DayItem.Logged(it) }
    val seconds: Long = games.sumOf { it.seconds }
    /** The most played first, whatever the order they are shown in. */
    private val most = games.sortedWith(compareByDescending<LogGame> { it.seconds }.thenBy { it.key }).map { it.key }
    /** The games with a color of their own in the bars; any more share one. */
    val colored: List<String> = most.take(COLORS)
    /** The games with a color in each bar from its foot up, the one played most lowest. All others stand on them as one piece. */
    val stacks: List<List<Pair<String, Long>>> = bars.map { b -> colored.mapNotNull { k -> b.parts[k]?.let { k to it } } }

    private companion object { const val COLORS = 8 }
}

internal object JournalLog {
    private class Made(val from: List<Any?>, val view: LogView)
    private var made: Made? = null

    val now: LogView
        get() {
            val far = JournalUi.far
            val days = JournalUi.counted
            val at: Any? = when (far) { LogFar.Day -> JournalUi.day; LogFar.All -> null; null -> JournalUi.time }
            val from = listOf(far, at, JournalUi.order, JournalUi.only, StatsData.version, days, JournalData.today)
            made?.takeIf { it.from == from }?.let { return it.view }
            val zone = JournalData.zone
            val games = when (far) {
                LogFar.Day -> PlayLog.games(days[JournalUi.day]?.sessions.orEmpty())
                LogFar.All -> all()
                null -> JournalUi.time.let { t -> PlayLog.games(days.values.filter { it.date in t && it.date <= JournalData.today }.flatMap { it.sessions }) }
            }
            val bars = when (far) { LogFar.Day -> PlayLog.hours(days[JournalUi.day], zone); LogFar.All -> emptyList(); null -> PlayLog.bars(JournalUi.time, days, JournalData.today) }
            return LogView(bars, PlayLog.ranked(games, JournalUi.order)).also { made = Made(from, it) }
        }

    /** Every game ever played, with the time that came from elsewhere. */
    private fun all(): List<LogGame> {
        val of = StatsData.sessions.groupBy { it.k }
        return StatsData.perGame.filter { (k, s) -> s > 0 && (JournalUi.only == null || k == JournalUi.only) }.map { (k, s) ->
            val own = of[k].orEmpty()
            LogGame(k, s, maxOf(own.size, StatsData.byKey[k]?.meta?.playCount ?: 0), own.maxOfOrNull { it.d } ?: 0L)
        }.sortedByDescending { it.seconds }
    }

    /** [key]'s whole play, as its own page says it. */
    fun story(key: String): PlayStory =
        PlayStory.of(StatsData.sessions.filter { it.k == key }, StatsData.perGame[key] ?: 0L, Store.get(key).playCount, JournalData.today, JournalData.zone)

    fun spanName(): String = when (JournalUi.far) { LogFar.Day -> Tx.s(R.string.journal_log_day); LogFar.All -> Tx.s(R.string.story_all); null -> StatsText.span(JournalUi.span) }
    fun orderName(o: LogOrder): String = Tx.s(when (o) { LogOrder.Time -> R.string.journal_log_by_time; LogOrder.Times -> R.string.journal_log_by_times; LogOrder.Longest -> R.string.journal_log_by_longest })
    /** What [g] is in its place for. */
    fun worth(g: LogGame): String = when (JournalUi.order) {
        LogOrder.Time -> formatPlayLong(g.seconds)
        LogOrder.Times -> if (g.times > 0) Tx.p(R.plurals.stats_sessions_count, g.times, g.times) else "–"
        LogOrder.Longest -> if (g.longest > 0) formatPlayLong(g.longest) else "–"
    }
}

/** The game the highlight is on; null while it is on the bars. */
private val chosen: LogGame? get() = (JournalUi.item as? DayItem.Logged)?.game

/** The colors of the log's games: the same in the bars and under the icons. */
@Composable
private fun logInks(view: LogView): Map<String, Color> = rememberInks(view.colored)

// ------------------------------------------------------------------------------------------------ the big screen

/** The game the log's page takes its color from: the one the highlight is on, or the most played in view. */
internal fun logLead(): String? = if (JournalUi.far == LogFar.All) chosen?.key else chosen?.key ?: JournalLog.now.colored.firstOrNull()

/** By itself on a page: with what is behind it. */
@Composable
internal fun LogBars(scene: StatView, form: ArtForm, left: PageLeft, modifier: Modifier) = Box(modifier.clipToBounds()) {
    val art = if (JournalUi.far == LogFar.All) logLead()?.let { JournalData.game(it) } else null
    val over = rememberArtIn(if (art == null) null else if (JournalUi.step != null) "list" else "all")
    PageGround(left, form, over)
    LogBars(scene, form, art, over)
}

/** [art]: the game all time is about, and how far its picture is in ([over]). */
@Composable
internal fun LogBars(scene: StatView, form: ArtForm, art: Game?, over: CoverIn) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val view = JournalLog.now
    val on = chosen
    val u = when (form) { ArtForm.Band -> 0.7f; else -> (maxHeight / 540.dp).coerceIn(0.7f, 1.3f) }
    val side = when (form) { ArtForm.Wide -> 48.dp * u; ArtForm.Side -> 34.dp * u; ArtForm.Band -> 24.dp }
    if (JournalUi.far == LogFar.All) { AllTime(scene, on, art, over, form, u, side); return@BoxWithConstraints }
    val ink = washInk
    val inks = logInks(view)
    // The page's name and words stand where the other layouts have them: as one goes over into another they stay.
    Column(Modifier.fillMaxSize().padding(horizontal = side).padding(top = when (form) { ArtForm.Wide -> 40.dp * u; ArtForm.Side -> 30.dp * u; ArtForm.Band -> 12.dp }, bottom = if (form == ArtForm.Band) 4.dp else 20.dp * u)) {
        // One height for both heads, so the bars under them stay where they are.
        val headH = (when (form) { ArtForm.Wide -> 174.dp * u; ArtForm.Side -> 196.dp * u; ArtForm.Band -> 92.dp }) * textRoom.coerceAtMost(1.3f)
        Box(Modifier.fillMaxWidth().height(headH)) {
            if (on != null) Chosen(on, if (JournalUi.far == LogFar.Day) JournalText.date(JournalUi.day) else scene.title, form, u, ink) else Whole(scene, view, form, u, ink)
        }
        Spacer(Modifier.height(if (form == ArtForm.Band) 6.dp else 16.dp * u))
        Bars(view, inks, on?.key, ink, Modifier.fillMaxWidth().weight(1f))
    }
}

/** The span and its time, and at the end the day or the month the highlight is on. */
@Composable
private fun Whole(scene: StatView, view: LogView, form: ArtForm, u: Float, ink: RowInk) = Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
    val base = LocalTextStyle.current
    val oneDay = JournalUi.far == LogFar.Day
    val day = JournalUi.day
    val band = form == ArtForm.Band
    val big = when (form) { ArtForm.Wide -> 56f * u; ArtForm.Side -> 44f * u; ArtForm.Band -> 32f }
    val small = base.copy(fontSize = (if (band) 14f else 17f * u).sp, lineHeight = (if (band) 19f else 23f * u).sp, fontWeight = FontWeight.SemiBold)
    Column(Modifier.weight(1f)) {
        // The room under the page's name that the other layouts have.
        if (!band) { PageName(ink, u); Spacer(Modifier.height((if (form == ArtForm.Wide) 26.dp else 10.dp) * u)) }
        FitText(if (oneDay) JournalText.date(day) else scene.title, base.copy(fontSize = (if (band) 16f else 20f * u).sp, lineHeight = (if (band) 21f else 26f * u).sp, fontWeight = FontWeight.Bold), Modifier.testTag("journal-span"), color = ink.quiet, minScale = 0.6f)
        if (view.seconds == 0L) {
            Text(if (oneDay) Tx.s(R.string.journal_day_none) else scene.none, Modifier.testTag("journal-none"), color = ink.ink, fontSize = (if (band) 20f else 26f * u).sp, lineHeight = (if (band) 27f else 34f * u).sp, fontWeight = FontWeight.ExtraBold, style = balanced())
            return@Column
        }
        FitText(formatPlayLong(view.seconds), base.copy(fontSize = big.sp, lineHeight = (big * 1.18f).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-time"), color = ink.ink, minScale = 0.5f)
        val games = Tx.p(R.plurals.story_games, view.items.size, view.items.size)
        ShrinkText(if (oneDay) games else scene.change ?: scene.line, small, Modifier.testTag("journal-change"), maxLines = if (form == ArtForm.Wide) 1 else 2, minScale = 0.75f, color = wayColor(if (!oneDay && scene.change != null) scene.way else 0, ink))
    }
    if (!oneDay && view.seconds > 0) Column(Modifier.fillMaxHeight().widthIn(max = if (form == ArtForm.Wide) 300.dp * u else 170.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Bottom) {
        val year = JournalUi.span == StatSpan.Year
        val bar = view.bars.firstOrNull { b -> b.day == if (year) day.withDayOfMonth(1) else day }
        FitText(if (year) JournalText.month(YearMonth.from(day)) else JournalText.brief(day), small, Modifier.testTag("journal-date"), color = ink.quiet, minScale = 0.7f)
        FitText(if (bar == null || bar.seconds == 0L) Tx.s(R.string.journal_day_none) else formatPlayLong(bar.seconds), base.copy(fontSize = (if (band) 18f else 24f * u).sp, lineHeight = (if (band) 24f else 32f * u).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-line"), color = ink.ink, minScale = 0.6f)
        // Its games, and the room for them where there are none.
        val cover = if (band) 20.dp else 30.dp * u
        Row(Modifier.padding(top = 6.dp).height(cover), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in bar?.parts.orEmpty().entries.sortedByDescending { it.value }.take(5)) key(k.key) { TiledCover(k.key, cover) }
        }
    }
}

/** A game's numbers, with the words for them: the time in view under its own name ([span]), the same as under its icon. */
@Composable
private fun figures(g: LogGame, span: String): List<Pair<String, String>> {
    val lang = Lang.revision.intValue
    val version = StatsData.version
    val all = JournalUi.far == LogFar.All
    return remember(g, span, all, lang, version) {
        val s = JournalLog.story(g.key)
        fun day(d: LocalDate) = if (d == JournalData.today) Tx.s(R.string.playstory_today) else JournalText.played(d)
        val times = if (all) s.times else g.times
        val average = if (all) s.average else if (g.times > 0) g.seconds / g.times else 0L
        listOfNotNull(
            (if (all) Tx.s(R.string.journal_log_total) else span) to formatPlayLong(if (all) s.seconds else g.seconds),
            times.takeIf { it > 0 }?.let { Tx.s(R.string.journal_log_times) to it.toString() },
            average.takeIf { it > 0 }?.let { Tx.s(R.string.journal_log_average) to formatPlayLong(it) },
            // Only known where every time played is.
            s.since?.let { Tx.s(R.string.journal_log_first) to day(it) },
            s.last?.let { Tx.s(R.string.journal_log_last) to day(it) },
        )
    }
}

/** The chosen game: its picture, its name and its numbers. */
@Composable
private fun Chosen(g: LogGame, span: String, form: ArtForm, u: Float, ink: RowInk) {
    val base = LocalTextStyle.current
    val name = base.forNames().copy(fontSize = (when (form) { ArtForm.Wide -> 30f * u; ArtForm.Side -> 25f * u; ArtForm.Band -> 18f }).sp, lineHeight = (when (form) { ArtForm.Wide -> 39f * u; ArtForm.Side -> 32f * u; ArtForm.Band -> 24f }).sp, fontWeight = FontWeight.ExtraBold)
    if (form == ArtForm.Wide) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp * u)) {
        key(g.key) { Landing(0) { TiledCover(g.key, 124.dp * u) } }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp * u)) {
            FitText(JournalData.title(g.key), name, Modifier.testTag("journal-log-name"), color = ink.ink, minScale = 0.6f)
            Figures(g, span, 5, u, ink.ink, ink.quiet)
        }
    } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (form == ArtForm.Band) 2.dp else 12.dp * u)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            key(g.key) { Landing(0) { TiledCover(g.key, if (form == ArtForm.Band) 24.dp else 60.dp * u) } }
            FitText(JournalData.title(g.key), name, Modifier.weight(1f).testTag("journal-log-name"), color = ink.ink, minScale = 0.6f)
        }
        Figures(g, span, 3, if (form == ArtForm.Band) 0.72f else u, ink.ink, ink.quiet)
    }
}

/** The numbers, [across] in a row, each under its words; they land one after the other. */
@Composable
private fun Figures(g: LogGame, span: String, across: Int, u: Float, on: Color, soft: Color) {
    val base = LocalTextStyle.current
    val tight = across < 5
    val word = base.copy(fontSize = (14f * u).coerceAtLeast(11f).sp, lineHeight = (18f * u).coerceAtLeast(14f).sp, fontWeight = FontWeight.SemiBold)
    val figure = base.copy(fontSize = ((if (tight) 19f else 21f) * u).coerceAtLeast(14f).sp, lineHeight = ((if (tight) 25f else 28f) * u).coerceAtLeast(18f).sp, fontWeight = FontWeight.ExtraBold)
    val all = figures(g, span)
    Column(Modifier.fillMaxWidth().testTag("journal-log-figures"), verticalArrangement = Arrangement.spacedBy((if (tight) 6.dp else 10.dp) * u)) {
        for ((r, row) in all.chunked(across).withIndex()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp * u)) {
            for ((i, f) in row.withIndex()) Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                FitText(f.first, word, color = soft, minScale = 0.7f)
                key(g.key) { Landing(r * across + i) { FitText(f.second, figure, color = on, minScale = 0.55f) } }
            }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** What has just come settles down into its place, [n] of them one after the other. */
@Composable
private fun Landing(n: Int, content: @Composable () -> Unit) {
    val down = remember { Animatable(if (Motion.still) 1f else 0f) }
    LaunchedEffect(Unit) { if (down.value < 1f) down.animateTo(1f, Motion.timed(190, n * 28, LinearOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { translationY = (1f - down.value) * -8.dp.toPx(); alpha = 0.35f + 0.65f * down.value }) { content() }
}

/** All time: the chosen game's art with its numbers on it. */
@Composable
private fun AllTime(scene: StatView, g: LogGame?, art: Game?, over: CoverIn, form: ArtForm, u: Float, side: Dp) = Box(Modifier.fillMaxSize()) {
    val base = LocalTextStyle.current
    if (art != null) PageArt(art, form, over)
    val ink = washInk
    val on = if (art != null) lerp(ink.ink, Color.White, over.come) else ink.ink
    val soft = if (art != null) lerp(ink.quiet, Color.White.copy(alpha = 0.8f), over.come) else ink.quiet
    val band = form == ArtForm.Band
    Box(Modifier.fillMaxSize().padding(horizontal = side).padding(top = if (band) 12.dp else if (form == ArtForm.Wide) 40.dp * u else 30.dp * u, bottom = if (band) 10.dp else 34.dp * u)) {
        if (!band) Column {
            Text(Tx.s(R.string.apps_journal_title), color = on.copy(alpha = 0.88f), fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            FitText(listOf(scene.title, formatPlayLong(JournalLog.now.seconds)).joinParts(), base.copy(fontSize = (17f * u).sp, lineHeight = (23f * u).sp, fontWeight = FontWeight.SemiBold), Modifier.testTag("journal-span"), color = soft, minScale = 0.7f)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (band) 2.dp else 12.dp * u)) {
            val size = when (form) { ArtForm.Wide -> 46f * u; ArtForm.Side -> 34f * u; ArtForm.Band -> 24f }
            ShrinkText(g?.let { JournalData.title(it.key) } ?: scene.none, base.forNames().copy(fontSize = size.sp, lineHeight = (size * 1.16f).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-log-name"), maxLines = if (band) 1 else 2, minScale = 0.55f, color = on)
            if (g != null) Figures(g, scene.title, if (form == ArtForm.Wide) 5 else 3, if (band) 0.72f else u, on, soft)
        }
    }
}

/** The time of each day, month or hour, the games in it one on the other, the one played most lowest. */
@Composable
private fun Bars(view: LogView, inks: Map<String, Color>, only: String?, ink: RowInk, modifier: Modifier) {
    val dir = if (isRtl) -1 else 1
    BoxWithConstraints(modifier.testTag("journal-log-bars").pointerInput(dir) {
        var pulled = 0f
        detectHorizontalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (abs(pulled) > size.width * 0.14f) JournalUi.turn(if (pulled * dir < 0) 1 else -1) }) { c, x -> c.consume(); pulled += x }
    }) {
        val bars = view.bars
        if (bars.isEmpty() || maxHeight < 24.dp) return@BoxWithConstraints
        val d = LocalDensity.current
        val rtl = isRtl
        val lang = Lang.revision.intValue
        val oneDay = JournalUi.far == LogFar.Day
        val span = JournalUi.span
        val base = LocalTextStyle.current
        val measurer = rememberTextMeasurer(cacheSize = 64)
        val small = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        val low = maxHeight < 90.dp
        // An hour has sixty minutes, whatever was played in it.
        val top = if (oneDay) maxOf(3600L, PlayLog.top(bars.maxOf { it.seconds })) else PlayLog.top(bars.maxOf { it.seconds })
        val marks = remember(top, small, lang, low, d) { (if (low) listOf(top) else listOf(top, top / 2)).map { measurer.measure(formatPlayLong(it), small, maxLines = 1, softWrap = false) } }
        val whole = constraints.maxWidth.toFloat()
        val sideW = marks.maxOf { it.size.width } + with(d) { 10.dp.toPx() }
        val slot = (whole - sideW) / bars.size
        val names = remember(bars.first().day, bars.first().hour, bars.size, oneDay, span, small, lang, d, slot) {
            fun of(style: Named?) = bars.map { b ->
                val s = when {
                    oneDay -> StatsText.hour(b.hour)
                    span == StatSpan.Year -> b.day!!.month.getDisplayName(style!!, Lang.regional)
                    span == StatSpan.Month -> b.day!!.dayOfMonth.toString()
                    else -> b.day!!.dayOfWeek.getDisplayName(style!!, Lang.regional)
                }
                measurer.measure(s, small, maxLines = 1, softWrap = false) to measurer.measure(s, small.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, softWrap = false)
            }
            of(Named.SHORT_STANDALONE).takeIf { l -> l.maxOf { it.second.size.width } <= slot || oneDay || span == StatSpan.Month } ?: of(Named.NARROW_STANDALONE)
        }
        val foot = names.maxOf { it.second.size.height } + with(d) { 8.dp.toPx() }
        val head = marks.first().size.height / 2f
        val field = (constraints.maxHeight - foot - head).coerceAtLeast(1f)
        // Every how many bars one is named, the first and then evenly: as many as stand clear of each other.
        val need = names.maxOf { it.second.size.width } + with(d) { 5.dp.toPx() }
        val every = (if (span == StatSpan.Month && !oneDay) listOf(1, 7, 14) else listOf(1, 2, 3, 4, 6, 12)).firstOrNull { it * slot >= need } ?: bars.size
        val at = if (oneDay) -1 else if (span == StatSpan.Year) JournalUi.day.monthValue - 1 else bars.indexOfFirst { it.day == JournalUi.day }
        // The bars grow in once, from the reading side; another time's do so again.
        val id = if (oneDay) JournalUi.day else JournalUi.time
        // Among other bars the highlight is there at once, not on its way from where it was on the last ones.
        val x by key(id) { animateFloatAsState(at.coerceAtLeast(0).toFloat(), Motion.glide(), label = "log-x") }
        val up = remember(id) { Animatable(if (Motion.still) 1f else 0f) }
        LaunchedEffect(id) { if (up.value < 1f) up.animateTo(1f, Motion.timed(460, easing = LinearEasing)) }
        val alone by animateFloatAsState(if (only != null) 1f else 0f, Motion.timed(160), label = "log-only")
        // Going back to all of them, the one left still has its color while the others get theirs.
        val last = remember { arrayOfNulls<String>(1) }
        if (only != null) last[0] = only
        val one = only ?: last[0]
        val rest = StatsInks.rest
        val quiet = lerp(ink.ground, ink.ink, 0.2f)
        val tap by rememberUpdatedState { p: Offset ->
            val i = (((if (rtl) whole - p.x else p.x) - sideW) / slot).toInt()
            bars.getOrNull(i)?.day?.let { if (oneDay) Unit else if (span == StatSpan.Year) JournalUi.tapMonth(YearMonth.from(it)) else JournalUi.tapDay(it) }
        }
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tap(it) } }) {
            /** From the reading side, as every place here is kept, to where it is drawn. */
            fun side(from: Float, w: Float) = if (rtl) size.width - from - w else from
            val foots = head + field
            for ((i, m) in marks.withIndex()) {
                val y = head + field * i / 2f
                drawRect(ink.ink.copy(alpha = 0.1f), Offset(side(sideW, whole - sideW), y), Size(whole - sideW, 1f))
                drawText(m, ink.quiet, Offset(side(0f, m.size.width.toFloat()), y - m.size.height / 2f))
            }
            drawRect(ink.ink.copy(alpha = 0.22f), Offset(side(sideW, whole - sideW), foots), Size(whole - sideW, 1.5f.dp.toPx()))
            if (at >= 0 && alone < 1f) {
                // On the bars the highlight is a place in the row, seen where nothing was played too.
                val line = 2.5.dp.toPx()
                // Where the bars stand close it is as wide as the name under it.
                val w = maxOf(slot, names[at].second.size.width + 8.dp.toPx()) - line
                val from = (sideW + slot * (x + 0.5f) - w / 2).coerceAtMost(whole - w - line / 2)
                val r = CornerRadius(minOf(10.dp.toPx(), w * 0.3f))
                drawRoundRect(ink.ink.copy(alpha = 0.09f * (1f - alone)), Offset(side(from, w), line / 2), Size(w, size.height - line), r)
                drawRoundRect(ink.part.copy(alpha = 1f - alone), Offset(side(from, w), line / 2), Size(w, size.height - line), r, Stroke(line))
            }
            val w = minOf(slot * 0.66f, 46.dp.toPx())
            val gap = if (w > 10.dp.toPx()) 2.dp.toPx() else 1.dp.toPx()
            for ((i, b) in bars.withIndex()) {
                if (b.seconds > 0) {
                    val t = ((up.value * 1.6f - 0.6f * i / bars.size)).coerceIn(0f, 1f)
                    val grown = 1f - (1f - t) * (1f - t) * (1f - t)
                    var y = foots
                    val r = minOf(6.dp.toPx(), w * 0.3f)
                    val high = field * b.seconds / top * grown
                    // One bar with round corners, whatever stands in it: colored ones as bricks, all others as one piece.
                    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset(side(sideW + slot * i + (slot - w) / 2, w), foots - high), Size(w, high)), CornerRadius(minOf(r, high / 2)))) }
                    clipPath(shape) {
                    fun piece(s: Long, c: Color, brick: Boolean) {
                        val h = field * s / top * grown
                        // What is too low for a gap under it touches the next: the bar as a whole is never higher than its time.
                        val cut = if (brick && h > gap * 2.5f) gap * (1f - alone) else 0f
                        val round = if (brick) minOf(r, (h - cut) / 2).coerceAtLeast(0f) * (1f - alone) else 0f
                        drawRoundRect(c, Offset(side(sideW + slot * i + (slot - w) / 2, w), y - h - if (cut > 0f) 0f else 1f), Size(w, if (cut > 0f) h - cut else h + 1f), CornerRadius(round))
                        y -= h
                    }
                    var left = b.seconds
                    for ((k, s) in view.stacks[i]) { left -= s; (inks[k] ?: rest).let { piece(s, if (k == one) it else lerp(it, quiet, alone), brick = true) } }
                    // The chosen one of the others stands lowest of them.
                    val own = if (one != null && one !in view.colored) b.parts[one] ?: 0L else 0L
                    if (own > 0) piece(own, lerp(rest, ink.part, alone), brick = false)
                    if (left > own) piece(left - own, lerp(rest, quiet, alone), brick = false)
                    }
                }
                val near = at >= 0 && i != at && every > 1 && abs(i - at) * slot < need
                if (i % every != 0 && (i != at || only != null) || near && only == null) continue
                val n = names[i].let { if (i == at && only == null) it.second else it.first }
                val later = b.day != null && b.day > JournalData.today
                val from = (sideW + slot * (i + 0.5f) - n.size.width / 2f).coerceIn(0f, (whole - n.size.width).coerceAtLeast(0f))
                drawText(n, if (i == at && only == null) ink.ink else if (later) ink.quiet.copy(alpha = 0.6f) else ink.quiet, Offset(side(from, n.size.width.toFloat()), foots + 5.dp.toPx()))
            }
        }
        // What a bar is, for those who hear it.
        for ((i, b) in bars.withIndex()) {
            val said = b.day?.let { if (span == StatSpan.Year) JournalText.monthYear(YearMonth.from(it)) else JournalText.date(it) } ?: StatsText.hour(b.hour)
            Box(Modifier.offset(x = with(d) { (sideW + slot * i).toDp() }).width(with(d) { slot.toDp() }).fillMaxHeight().semantics {
                contentDescription = listOf(said, if (b.seconds > 0) formatPlayLong(b.seconds) else Tx.s(R.string.journal_day_none)).joinToString(", ")
                if (b.day != null) onClick { if (span == StatSpan.Year) JournalUi.tapMonth(YearMonth.from(b.day)) else JournalUi.tapDay(b.day); true }
            }.testTag(if (oneDay) "journal-hour" else if (span == StatSpan.Year) "journal-month-tile" else "journal-day"))
        }
    }
}

// ------------------------------------------------------------------------------------------------ the icons

/** The games of what is in view, as icons: the highlighted one comes forward. */
@Composable
internal fun LogIcons(modifier: Modifier, ink: RowInk, form: ArtForm) {
    val side = when (form) { ArtForm.Wide -> 36.dp; ArtForm.Side -> if (oneNarrow) 16.dp else 28.dp; ArtForm.Band -> 24.dp }
    val band = form == ArtForm.Band
    val view = JournalLog.now
    val base = LocalTextStyle.current
    Column(modifier.fillMaxSize().background(ink.ground).padding(top = if (band) 8.dp else 26.dp, bottom = if (band) 8.dp else 16.dp).testTag("journal-log")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = side), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val size = if (form == ArtForm.Wide) 25f else if (band) 17f else 21f
            FitText(JournalLog.orderName(JournalUi.order), base.copy(fontSize = size.sp, lineHeight = (size * 1.32f).sp, fontWeight = FontWeight.ExtraBold), Modifier.weight(1f).testTag("journal-log-order"), color = ink.ink, minScale = 0.6f)
            if (view.items.isNotEmpty()) Text(Tx.p(R.plurals.story_games, view.items.size, view.items.size), color = ink.quiet, fontSize = (if (band) 13 else 15).sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(if (band) 2.dp else 8.dp))
        if (view.items.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = side)) {
            Text(Tx.s(if (StatsData.days.isEmpty()) R.string.journal_empty else R.string.journal_day_none), Modifier.testTag("journal-empty"), color = ink.quiet, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
        } else Icons(view, ink, band, side, Modifier.fillMaxWidth().weight(1f))
        Box(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = if (band) 4.dp else 10.dp), contentAlignment = Alignment.CenterStart) { FitHints(Modifier.underGameMenu().awayUnderFront()) { JournalHints() } }
    }
}

@Composable
private fun Icons(view: LogView, ink: RowInk, band: Boolean, side: Dp, modifier: Modifier) = BoxWithConstraints(modifier) {
    val d = LocalDensity.current
    // The ring of an icon at the edge stands in the margin.
    val out = 10.dp
    val inner = maxWidth - (side - out) * 2
    // A few games stand larger than many.
    val least = if (band) 92.dp else if (view.items.size <= 6) 150.dp else 112.dp
    val across = (inner / (least * textRoom.coerceAtMost(1.3f))).toInt().coerceIn(3, 9)
    SideEffect { JournalUi.across = across }
    val cell = inner / across
    val wordH = (if (band) 18.dp else 24.dp) * textRoom.coerceAtMost(1.4f)
    val under = wordH + if (band) 22.dp else 27.dp
    val lines = (view.items.size + across - 1) / across
    // More games under it fade out at the edge, on a small screen over no more than the gap between two rows.
    val edge = if (band) 8.dp else FadeEdge
    val cover = (cell - if (band) 20.dp else 30.dp).let { c ->
        // Rows whose times begin in view are whole, over the edge: the covers get smaller for it. A few games stand there all together.
        val rows = if (!band && view.items.size <= 6) lines else (((maxHeight - c - 14.dp) / (c + under)).toInt() + 1).coerceIn(1, lines)
        minOf(c, maxOf((maxHeight - if (rows == lines) 1.dp else edge) / rows - under, c * 0.6f))
    }
    val high = cover + under
    val at = if (JournalUi.inDay) JournalUi.pick else -1
    val id = listOf(JournalUi.far, if (JournalUi.far == LogFar.Day) JournalUi.day else JournalUi.time, JournalUi.only)
    key(id) {
        val state = rememberLazyGridState()
        LaunchedEffect(at, view) {
            val row = at.coerceAtLeast(0) / across
            val px = with(d) { high.toPx() }
            val now = state.firstVisibleItemIndex / across * px + state.firstVisibleItemScrollOffset
            val room = state.layoutInfo.viewportSize.height.toFloat()
            if (room <= 0f) return@LaunchedEffect
            // As little as it takes for the whole row to be in sight, with a little of the next one.
            val peek = minOf(px * 0.3f, ((room - px) / 2).coerceAtLeast(0f))
            val foot = maxOf(peek, with(d) { edge.toPx() }).coerceAtMost((room - px).coerceAtLeast(0f))
            val head = minOf(peek, (room - px - foot).coerceAtLeast(0f))
            val to = now.coerceIn((row + 1) * px + foot - room, row * px - head).coerceAtLeast(0f)
            if (abs(to - now) < 1f) return@LaunchedEffect
            val far = abs(to - now) > room * 1.5f || Motion.still
            if (far) state.scrollToItem((to / px).toInt() * across, (to % px).toInt()) else state.animateScrollToItem((to / px).toInt() * across, (to % px).toInt())
        }
        val inks = logInks(view)
        LazyVerticalGrid(GridCells.Fixed(across), Modifier.fillMaxSize().padding(horizontal = side - out).fadingEdges(state, length = edge, dpad = false).testTag("journal-log-icons"), state) {
            items(view.items.size, key = { (view.items[it] as DayItem.Logged).game.key }) { i ->
                val g = (view.items[i] as DayItem.Logged).game
                Icon(g, i, i == at, cover, high, wordH, band, inks[g.key] ?: StatsInks.rest, ink)
            }
        }
    }
}

@Composable
private fun Icon(g: LogGame, i: Int, on: Boolean, cover: Dp, high: Dp, wordH: Dp, band: Boolean, color: Color, ink: RowInk) {
    val lift = animateFloatAsState(if (on) 1f else 0f, Motion.lit(on, Motion.glide()), label = "log-icon")
    val worth = JournalLog.worth(g)
    val name = JournalData.title(g.key)
    val corner = cover * 0.22f
    Column(
        Modifier.fillMaxWidth().height(high).semantics(mergeDescendants = true) { contentDescription = "$name, $worth"; selected = on; onClick { JournalUi.tapItem(i); true } }
            .pointerInput(i) { detectTapGestures { JournalUi.tapItem(i) } }.testTag(if (on) "journal-item-on" else "journal-item"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(if (band) 10.dp else 12.dp))
        Box(Modifier.size(cover).graphicsLayer { val s = 1f + 0.07f * lift.value; scaleX = s; scaleY = s }.drawBehind {
            if (lift.value <= 0.01f) return@drawBehind
            val o = 4.dp.toPx()
            drawRoundRect(ink.part, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(corner.toPx() + o), Stroke(3.dp.toPx()), alpha = lift.value.coerceIn(0f, 1f))
        }) { TiledCover(g.key, cover) }
        Row(Modifier.fillMaxWidth().padding(top = if (band) 9.dp else 11.dp).height(wordH).padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            // The color it has in the bars; all time has none.
            if (JournalUi.far != LogFar.All) { Box(Modifier.size(if (band) 6.dp else 8.dp).background(color, CircleShape)); Spacer(Modifier.width(if (band) 4.dp else 6.dp)) }
            FitText(worth, LocalTextStyle.current.copy(fontSize = (if (band) 12 else 14).sp, lineHeight = (if (band) 16 else 19).sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold), Modifier.weight(1f, fill = false), color = if (on) ink.ink else ink.quiet, minScale = 0.7f)
        }
    }
}
