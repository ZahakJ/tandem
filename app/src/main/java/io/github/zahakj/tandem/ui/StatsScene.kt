package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.CalendarSystem
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameShot
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.JournalDay
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.Change
import io.github.zahakj.tandem.data.Daypart
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatTime
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.StatsStories
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlans
import kotlin.math.min
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.everPlayed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle

/*
 * What a week, a month, a year or a list of games says, for the Journal: the figure, the words against the time before,
 * the games ranked, and the hills they make. data/StatsRange.kt owns the times and decides what may be said; all sums
 * are the Journal's own. The pages are JournalPages.kt, their buttons JournalUi.kt.
 */

/** A list one step in from the week, month and year. */
internal sealed interface StatStep {
    data object All : StatStep
    data object Systems : StatStep
    data object Library : StatStep
    data class Status(val id: String) : StatStep

    companion object {
        const val TOP = "top"
        const val UNSORTED = "unsorted"
    }
}

/** One thing that stands in the picture and in the list. */
internal class Hill(
    val key: String, val name: String, val amount: Long, val value: String, val sub: String,
    /** Its game, for its picture and its color; or the color itself. */
    val game: Game? = null, val color: Color? = null,
    /** What [sub] says: more than before (1), less (-1), neither (0). */
    val way: Int = 0,
    /** [value] where there is little room. */
    val short: String = value,
    /** Said after [sub] where the picked one is told in full. */
    val more: String = "",
    /** Of a system or a status: the game whose art stands for it. */
    val face: Game? = null,
    val act: (() -> Unit)? = null,
)

/** What a view of Stats shows. */
internal class StatView(
    val title: String, val hills: List<Hill>, val facts: List<Pair<String, String>> = emptyList(),
    /** The large figure, and the lines under it: against the time before (and which way), and how many games and days. */
    val figure: String = "", val change: String? = null, val way: Int = 0, val line: String = "",
    /** [change] where there is little room: "+1 h 35 min". */
    val less: String? = null,
    /** The time before and its total. */
    val before: String? = null,
    /** The dates it covers. */
    val dates: String = "",
    /** What A does on a row, as its hint says it. */
    val hint: String? = null,
    /** Said when there is nothing. */
    val none: String = "", val noneMore: String = "",
    /** In the empty list's place: what to do for something to come there. */
    val how: String? = null,
    val page: StatPage? = null,
    /** A status's games: each with its picture behind the figures. */
    val games: Boolean = false,
    /** [line] says what to do here, and is there in full however many lines it takes. */
    val tip: Boolean = false,
)

/**
 * What the figures come from. Hidden games stay out of it while they are hidden. It is worked out beside the page whenever the
 * play data changes, open or not, so the page opens on what is known already; [version] counts only what really differs.
 */
object StatsData {
    var version by mutableIntStateOf(0)
        private set

    /** What everything here is worked out from. */
    private class From(val sessions: List<PlaySession>, val meta: Map<String, GameMeta>, val libs: List<PlatformLibrary>?, val own: Any, val view: Any, val today: LocalDate, val zone: ZoneId) {
        /** The same games may be told of, on the same day. */
        fun near(o: From) = view == o.view && today == o.today && zone == o.zone
        fun same(o: From) = sessions === o.sessions && meta === o.meta && libs === o.libs && own == o.own && near(o)

        companion object {
            fun now() = From(HomeStore.sessions, Store.meta, Libraries.all, OwnStore.data, Privacy.view, JournalData.clock?.invoke() ?: LocalDate.now(JournalData.zone), JournalData.zone)
        }
    }

    private class Made(val sessions: List<PlaySession>, val days: Map<LocalDate, JournalDay>, val games: List<Game>, val byKey: Map<String, Game>, val perGame: Map<String, Long>, val today: LocalDate)

    @Volatile private var from: From? = null
    @Volatile private var made = Made(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), LocalDate.now())

    internal val sessions: List<PlaySession> get() = made.sessions
    /** The days with play, every game of them. */
    internal val days: Map<LocalDate, JournalDay> get() = made.days
    internal val games: List<Game> get() = made.games
    internal val byKey: Map<String, Game> get() = made.byKey
    /** How long each game was played, the ones that are gone too ([PlayFacts.perGame]). */
    internal val perGame: Map<String, Long> get() = made.perGame
    internal val today: LocalDate get() = made.today

    private fun make(f: From): Made {
        val sessions = f.sessions.filter { Privacy.canShowKey(it.k) }
        return Made(sessions, JournalDays.byDay(sessions, f.zone).filterKeys { it <= f.today }, Libraries.games.filter { Privacy.canShow(it) }, Libraries.games.associateBy { it.key }, PlayFacts.perGame(), f.today)
    }

    /** Whether [next], worked out from [now], says anything that is not known yet. */
    private fun differs(now: From, next: Made): Boolean {
        val f = from ?: return true
        val m = made
        return !f.near(now) || f.own != now.own || m.sessions != next.sessions || m.perGame != next.perGame || m.games != next.games || next.games.any { f.meta[it.key] != now.meta[it.key] }
    }

    private fun put(now: From, next: Made, differs: Boolean) {
        from = now
        if (differs) { made = next; version++ }
    }

    /** All of it, at once. */
    fun gather() {
        val now = From.now()
        val next = make(now)
        put(now, next, differs(now, next))
    }

    /** For the page as it opens: what is known stands, unless nothing is, it is of another day, or a game in it was hidden since. */
    internal fun ready() {
        val f = from
        val now = From.now()
        if (f == null || !f.near(now) || !f.same(now) && !(games.all { Privacy.canShow(it) } && perGame.keys.all { Privacy.canShowKey(it) })) gather()
    }

    /** Works it out again off the main thread, if anything it comes from has changed. */
    internal suspend fun refresh() {
        val had = from
        val now = From.now()
        if (had?.same(now) == true) return
        val (next, differs) = withContext(Dispatchers.Default) { make(now).let { it to differs(now, it) } }
        // A game was hidden, or the page opened, while this was being added up: that is taken care of there.
        if (from === had && Privacy.view == now.view && Store.meta === now.meta) put(now, next, differs)
    }
}

/** What was chosen for the spans. */
internal object StatsLook {
    private val look get() = ToolsStore.of(ToolPlans.Journal)
    val layout: String get() = look.layout(ToolPlans.Journal)
    /** A span as a hill for each game, over its days or months. */
    val hills: Boolean get() = layout == ToolPlans.HILLS
    /** A span as bars of time over the games as icons. */
    val log: Boolean get() = layout == ToolPlans.LOG
    val opensOn: StatSpan get() = span(look.value(ToolPlans.Journal, ToolPlans.OPENS))
    /** What changed against the time before is said. */
    val before: Boolean get() = look.value(ToolPlans.Journal, ToolPlans.BEFORE) == ToolChoice.ON

    fun span(id: String): StatSpan = when (id) { "month" -> StatSpan.Month; "year" -> StatSpan.Year; else -> StatSpan.Week }
}

// ---------------------------------------------------------------------------------------------------- the words

/** Stats in words. What may be said is data/StatsRange.kt's to decide. */
internal object StatsText {
    fun span(s: StatSpan): String = Tx.s(when (s) { StatSpan.Week -> R.string.story_span_week; StatSpan.Month -> R.string.story_span_month; StatSpan.Year -> R.string.story_span_year })
    private fun pair(a: String, b: String) = Tx.s(R.string.story_pair, a, b)

    /** Whole hours, to the nearest, from ten hours up: under that the minutes are too much of it to leave out. */
    fun hours(seconds: Long): String = if (seconds < 36_000) formatPlayLong(seconds) else ((seconds + 1800) / 3600).toInt().let { Tx.p(R.plurals.menus_time_long_hours, it) }

    /** "7 PM", or "19:00" where the handheld has 24 hours. */
    fun hour(h: Int): String {
        val at = java.util.Date(LocalDate.of(2026, 1, 1).atTime(h, 0).atZone(JournalData.zone).toInstant().toEpochMilli())
        if (android.text.format.DateFormat.is24HourFormat(Tx.context)) return Tx.time(at)
        return Tx.numbers(java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Lang.locale, "h"), Lang.locale).format(at)).replace('\u202F', ' ')
    }

    private fun steps(t: StatTime) = StatTimes.stepsTo(t.span, t.from, StatsData.today, JournalData.first)

    /** "This week", "Last week" or its dates; "December", with its year when it isn't this one; "2026". */
    fun title(t: StatTime): String = when (t.span) {
        StatSpan.Week -> when (steps(t)) { 0 -> Tx.s(R.string.story_tab_week); 1 -> Tx.s(R.string.story_last_week); else -> dates(t) }
        StatSpan.Month -> if (Dates.choice.main == CalendarSystem.Gregorian && t.from.year == StatsData.today.year) named(t).replaceFirstChar { it.titlecase(Lang.locale) } else named(t)
        StatSpan.Year -> Tx.numbers(t.from.year.toString())
    }

    /** A month or a year inside a sentence, its letters as the language writes them there: "qu'en novembre". */
    internal fun named(t: StatTime): String = when {
        t.span != StatSpan.Month -> title(t)
        Dates.choice.main == CalendarSystem.Gregorian && t.from.year == StatsData.today.year -> t.from.month.getDisplayName(TextStyle.FULL_STANDALONE, Lang.locale)
        else -> Dates.main(t.from, DateKind.JournalMonth)
    }

    /** What the time before [t] is called on the picture. */
    fun before(t: StatTime): String = if (t.span == StatSpan.Week && steps(t) > 0) Tx.s(R.string.story_week_before) else title(t.before)

    /** "Dec 21 to 27", as the language and the handheld's region write it; a week over New Year names its year once at most, or its row has no room. */
    fun dates(t: StatTime, today: LocalDate = StatsData.today): String {
        if (t.span == StatSpan.Year) return Tx.numbers(t.from.year.toString())
        if (Dates.choice.main != CalendarSystem.Gregorian) return Dates.main(t.from, DateKind.DayMonth) + " – " + Dates.main(t.to, DateKind.DayMonth)
        val utc = android.icu.util.TimeZone.getTimeZone("UTC")
        val near = today.year == t.from.year || today.year == t.to.year
        val s = if (t.from.year != t.to.year) {
            fun day(d: LocalDate, skeleton: String) = android.icu.text.DateFormat.getInstanceForSkeleton(skeleton, Lang.regional).apply { timeZone = utc }.format(java.util.Date(d.toEpochDay() * 86_400_000L))
            day(t.from, "MMMd") + " – " + day(t.to, if (near) "MMMd" else "yMMMd")
        } else android.icu.text.DateIntervalFormat.getInstance(if (near) "MMMd" else "yMMMd", Lang.regional).apply { timeZone = utc }
            .format(android.icu.util.DateInterval(t.from.toEpochDay() * 86_400_000L, t.to.toEpochDay() * 86_400_000L))
        return Tx.numbers(if (Lang.locale.language == "en") s.replace(DASH, " to ") else s)
    }

    /** The dash of a stretch of dates, with the thin spaces some regions write about it. */
    private val DASH = Regex("[\\s\\u2009\\u202F\\u00A0]*–[\\s\\u2009\\u202F\\u00A0]*")

    internal fun change(t: StatTime, seconds: Long, before: Long): Pair<String, Int>? {
        if (seconds == 0L || before == 0L) return null
        val d = seconds - before
        if (kotlin.math.abs(d) < 60) return Tx.s(R.string.story_same) to 0
        val by = formatPlayLong(kotlin.math.abs(d))
        val up = d > 0
        val s = when {
            t.span != StatSpan.Week -> Tx.s(if (up) R.string.story_named_more else R.string.story_named_less, by, named(t.before))
            steps(t) == 0 -> Tx.s(if (up) R.string.story_week_more else R.string.story_week_less, by)
            else -> Tx.s(if (up) R.string.story_prior_more else R.string.story_prior_less, by)
        }
        return s to if (up) 1 else -1
    }

    private fun sittings(n: Int) = Tx.p(R.plurals.stats_sessions_count, n, n)

    fun time(t: StatTime): StatView {
        val zone = JournalData.zone
        val p = StatPage(t, JournalUi.counted, StatsData.today, zone)
        val against = StatsLook.before && p.before > 0
        // Not over yet: less than the whole of the time before says nothing about it.
        val here = StatsData.today in t
        // With nothing played before, all would be new: how often says more.
        val first = p.games.all { it.change is Change.New }
        val hills = p.games.map { r ->
            val c = r.change
            val (sub, way) = when {
                !StatsLook.before || first -> sittings(r.sittings) to 0
                c is Change.New -> Tx.s(R.string.story_change_new) to 1
                c is Change.By && c.seconds >= 60 -> Tx.s(R.string.story_change_more, formatPlayLong(c.seconds)) to 1
                c is Change.By && c.seconds <= -60 -> Tx.s(R.string.story_change_less, formatPlayLong(-c.seconds)) to if (here) 0 else -1
                else -> Tx.s(R.string.story_change_same) to 0
            }
            Hill(r.key, sessionTitle(r.key, StatsData.byKey[r.key]), r.seconds, formatPlayLong(r.seconds), sub, game = StatsData.byKey[r.key], way = way, short = formatPlayLong(r.seconds)) { JournalUi.keepOne(r.key) }
        }
        val facts = ArrayList<Pair<String, String>>()
        p.longest?.let { s ->
            val day = StatsStories.dayOf(s.s, zone)
            facts += Tx.s(R.string.story_longest) to pair(formatPlayLong(s.d), if (t.span == StatSpan.Week) day.dayOfWeek.getDisplayName(TextStyle.FULL, Lang.locale) else Dates.main(day, DateKind.DayMonth))
        }
        val b = p.daypart
        if (b != null) facts += Tx.s(R.string.story_daypart) to Tx.s(when (b) { Daypart.Morning -> R.string.story_daypart_morning; Daypart.Afternoon -> R.string.story_daypart_afternoon; Daypart.Evening -> R.string.story_daypart_evening; Daypart.Night -> R.string.story_daypart_night })
        else if (p.played > 0) facts += Tx.s(R.string.story_days_played) to p.played.toString()
        val ever = StatsData.days.isNotEmpty()
        val none = when {
            !ever -> Tx.s(R.string.story_empty)
            !here -> Tx.s(R.string.story_none_then)
            else -> Tx.s(when (t.span) { StatSpan.Week -> R.string.story_none_week; StatSpan.Month -> R.string.story_none_month; StatSpan.Year -> R.string.story_none_year })
        }
        val c = if (against) change(t, p.seconds, p.before) else null
        val line = listOf(
            Tx.p(R.plurals.story_games, hills.size, hills.size),
            if (t.span == StatSpan.Week && p.toGo > 0) Tx.p(R.plurals.story_to_go, p.toGo) else Tx.p(R.plurals.story_days_count, p.played),
        ).joinParts()
        return StatView(
            title(t), hills, facts, figure = if (hills.isEmpty()) "" else formatPlayLong(p.seconds), change = c?.first, way = c?.second?.let { if (here) kotlin.math.max(it, 0) else it } ?: 0, less = c?.takeIf { it.second != 0 }?.let { Tx.s(if (it.second > 0) R.string.story_change_more else R.string.story_change_less, formatPlayLong(kotlin.math.abs(p.seconds - p.before))) }, line = if (hills.isEmpty()) "" else line,
            before = if (against) listOf(before(t), formatPlayLong(p.before)).joinParts() else null, dates = dates(t),
            hint = Tx.s(R.string.story_hint_days), none = none, noneMore = if (ever) "" else Tx.s(R.string.story_empty_more), page = p,
        )
    }

    /** Everything ever played, imported time included, and how many times: the history's, or what came with the game where it has none. */
    fun all(): StatView {
        val timed = StatsData.games.filter { it.key in StatsData.perGame }
        // A game that is gone but whose history was kept still stands: the total is the one the Journal and Achievements say.
        val times = StatsData.sessions.groupingBy { it.k }.eachCount()
        val gone = StatsData.perGame.filterKeys { it !in StatsData.byKey }.map { (k, s) ->
            val n = times[k] ?: 0
            val on = SmartFolders.systemName(k.substringBefore('/'))
            Hill(k, sessionTitle(k, null), s, formatPlayLong(s), if (n > 0) sittings(n) else on, short = formatPlayLong(s), more = if (n > 0) on else "")
        }
        val here = timed.map { g ->
            val s = StatsData.perGame.getValue(g.key)
            val n = times[g.key] ?: g.meta.playCount
            Hill(g.key, g.title, s, formatPlayLong(s), if (n > 0) sittings(n) else g.platform.name, game = g, short = formatPlayLong(s), more = if (n > 0) g.platform.name else "") { JournalUi.play(g) }
        }
        val hills = (here + gone).sortedByDescending { it.amount }
        return StatView(Tx.s(R.string.story_all), hills, figure = if (hills.isEmpty()) "" else formatPlayLong(hills.sumOf { it.amount }), line = Tx.p(R.plurals.story_games, hills.size, hills.size), hint = Tx.s(R.string.apps_upnext_play), none = Tx.s(R.string.story_empty), noneMore = Tx.s(R.string.story_empty_more))
    }

    /** As [all], by system: a game that is gone counts for the system it was on, so both pages say the same time. */
    fun systems(): StatView {
        val names = StatsData.games.associate { it.platform.id to it.platform.name }
        val per = StatsData.perGame.entries.groupBy { (k, _) -> StatsData.byKey[k]?.platform?.id ?: k.substringBefore('/') }.map { (id, l) -> Triple(id, l.sumOf { it.value }, l) }.sortedByDescending { it.second }
        val hills = per.map { (id, s, l) -> val n = l.size; Hill("sys:$id", names[id] ?: SmartFolders.systemName(id), s, formatPlayLong(s), Tx.p(R.plurals.story_games, n, n), color = SystemColors.of(id), short = formatPlayLong(s), face = l.filter { it.key in StatsData.byKey }.maxByOrNull { it.value }?.let { StatsData.byKey[it.key] }) }
        return StatView(Tx.s(R.string.stats_by_system), hills, figure = if (hills.isEmpty()) "" else formatPlayLong(per.sumOf { it.second }), line = Tx.p(R.plurals.story_systems, hills.size), none = Tx.s(R.string.story_empty), noneMore = Tx.s(R.string.story_empty_more))
    }

    private class Shelf(val id: String, val name: String, val color: Color, val games: List<Game>, val sub: String, val caption: (Game) -> String)

    // Sorted by a key read once for each: a game's details may change while its shelf is made, and a sort that reads them
    // again at each comparison gives up then.
    private inline fun <K : Comparable<K>> List<Game>.keyed(key: (Game) -> K): List<Game> = map { key(it) to it }.sortedBy { it.first }.map { it.second }
    private inline fun <K : Comparable<K>> List<Game>.keyedDescending(key: (Game) -> K): List<Game> = map { key(it) to it }.sortedByDescending { it.first }.map { it.second }

    private fun shelves(): List<Shelf> {
        val games = StatsData.games
        val by = games.filter { it.meta.playStatus != null }.groupBy { it.meta.playStatus!! }
        fun of(s: GameStatus) = by[s].orEmpty()
        val playing = of(GameStatus.Playing).keyedDescending { maxOf(PlayFacts.lastPlayed(it), it.meta.statusAt) }
        val backlog = of(GameStatus.Backlog).keyed { it.meta.statusAt }
        val beaten = (of(GameStatus.Finished) + of(GameStatus.Completed)).keyedDescending { it.meta.finishedAt }
        val top = games.mapNotNull { g -> g.myRating?.let { Triple(it, g.title, g) } }.sortedWith(compareByDescending<Triple<Int, String, Game>> { it.first }.thenBy { it.second }).take(20).map { it.third }
        fun shelf(s: GameStatus, name: String, list: List<Game>, sub: String) = Shelf(s.id, name, s.color, list, sub) { shelfCaption(it, s) }
        return (listOf(
            shelf(GameStatus.Playing, GameStatus.Playing.label, playing, playing.firstOrNull()?.let { Tx.s(R.string.stats_library_playing_latest, brief(it.title)) }.orEmpty()),
            shelf(GameStatus.Backlog, GameStatus.Backlog.label, backlog, ""),
            shelf(GameStatus.Finished, Tx.s(R.string.home_collection_finished), beaten, ""),
            shelf(GameStatus.Shelved, GameStatus.Shelved.label, of(GameStatus.Shelved).keyedDescending { it.meta.statusAt }, ""),
            shelf(GameStatus.Endless, GameStatus.Endless.label, of(GameStatus.Endless).keyedDescending { it.meta.playSeconds }, ""),
        ) + OwnStore.data.statuses.map { s ->
            Shelf(s.id, s.name, s.color, games.filter { it.meta.status == s.id }.keyedDescending { it.meta.statusAt }, "") { if (it.meta.playSeconds >= 60) formatPlayLong(it.meta.playSeconds) else s.name }
        } + Shelf(StatStep.TOP, Tx.s(R.string.stats_library_shelf_top), Palette.Butter, top, "") { g -> g.myRating?.let { "★ ${RatingUi.stars(it)}" }.orEmpty() }).filter { it.games.isNotEmpty() }
    }

    /** "About 12 h to clear", from the main story of the backlog games that have one; said to be more when some have none. */
    private fun backlogLeft(backlog: List<Game>): String? {
        val timed = backlog.mapNotNull { it.meta.timeToBeat?.main?.takeIf { s -> s > 0 } }
        if (timed.isEmpty()) return null
        val sum = timed.sumOf { it.toLong() }
        // "At least" stays true rounded down; "about" goes to the nearer half hour.
        return if (timed.size < backlog.size) Tx.s(R.string.story_backlog_least, formatPlayLong(roughly(sum, down = true)))
        else Tx.s(R.string.story_backlog_about, formatPlayLong(roughly(sum, down = false)))
    }

    /** A title for a row's small line, cut here so that its end is where it is cut in either direction of writing. */
    internal fun brief(title: String): String = if (title.length <= 14) title else title.take(13).trimEnd() + "…"

    /** [seconds] to the half hour from an hour up, written like every other time on these pages. */
    internal fun roughly(seconds: Long, down: Boolean): Long =
        if (seconds < 3600) seconds else if (down) seconds / 1800 * 1800 else (seconds + 900) / 1800 * 1800

    fun library(): StatView {
        val all = shelves()
        val games = StatsData.games
        val hills = all.map { s -> Hill(s.id, s.name, s.games.size.toLong(), Tx.p(R.plurals.story_games, s.games.size, s.games.size), s.sub, color = s.color, face = s.games.firstOrNull()) { JournalUi.stepIn(StatStep.Status(s.id)) } }.toMutableList()
        val loose = games.filter { it.meta.status == null && it.meta.everPlayed }
        val unsorted = loose.size
        // Games played that have no status yet: A sorts them, one at a time.
        if (unsorted > 0) hills += Hill(StatStep.UNSORTED, Tx.s(R.string.story_unsorted), unsorted.toLong(), Tx.p(R.plurals.story_games, unsorted, unsorted), Tx.s(R.string.story_unsorted_sub), color = Palette.Lavender, face = loose.map { PlayFacts.lastPlayed(it) to it }.maxByOrNull { it.first }?.second) { Sounds.select(); StatusSorter.open() }
        val with = games.count { it.meta.playStatus != null }
        val beaten = games.filter { it.meta.playStatus?.beaten == true }
        val year = StatsData.today.year
        val thisYear = beaten.count { it.meta.finishedAt > 0 && StatsStories.dayOf(it.meta.finishedAt, JournalData.zone).year == year }
        val done = beaten.count { it.meta.playStatus == GameStatus.Completed }
        val facts = if (beaten.isEmpty()) emptyList() else listOf(
            Tx.s(R.string.story_finished_year) to thisYear.toString(),
            GameStatus.Completed.label to Tx.s(R.string.story_completed_of, done, beaten.size),
        )
        return StatView(
            Tx.s(R.string.story_library), hills, facts, figure = if (with == 0) "" else Tx.p(R.plurals.story_games, with, with),
            line = if (with == 0) Tx.s(R.string.stats_library_empty) else backlogLeft(games.filter { it.meta.playStatus == GameStatus.Backlog }).orEmpty(), hint = Tx.s(R.string.journal_hint_open), none = Tx.s(R.string.stats_library_none), how = Tx.s(R.string.stats_library_empty), tip = with == 0,
        )
    }

    /** A status's games, one step in: each with what its shelf says of it. */
    fun status(id: String): StatView {
        val s = shelves().firstOrNull { it.id == id } ?: return StatView("", emptyList(), games = true)
        val hills = s.games.map { g -> Hill(g.key, g.title, g.meta.playSeconds, if (g.meta.playSeconds >= 60) formatPlayLong(g.meta.playSeconds) else "", s.caption(g), game = g) { JournalUi.play(g) } }
        return StatView(s.name, hills, line = Tx.p(R.plurals.story_games, hills.size, hills.size), hint = Tx.s(R.string.apps_upnext_play), games = true)
    }

    fun scene(time: StatTime, step: StatStep?): StatView = when (step) {
        StatStep.All -> all()
        StatStep.Systems -> systems()
        StatStep.Library -> library()
        is StatStep.Status -> status(step.id)
        null -> time(time)
    }
}

/** The games whose pictures are drawn. */
internal fun pictured(scene: StatView): List<String> = scene.hills.take(StatsStories.NAMED).filter { it.game != null }.map { it.key }.distinct()

/** The colors and pictures [scene] will have, for painting it before it is asked for. */
internal suspend fun dressed(ctx: android.content.Context, scene: StatView): Pair<Map<String, Color>, Map<String, Bitmap>> {
    val keys = scene.hills.take(StatsStories.NAMED).map { it.key }
    val inks = StatsAhead.inks(keys, coversOf(ctx, keys), Themes.live)
    return inks to pictured(scene).mapNotNull { k -> StatsArt.load(ctx, k)?.let { k to it } }.toMap()
}

/** The colors of what is in view, by key: the same on both screens. */
@Composable
internal fun inksOf(scene: StatView): Map<String, Color> {
    val top = remember(scene) { scene.hills.take(StatsStories.NAMED) }
    if (top.any { it.color != null }) {
        val look = Themes.live
        return remember(top, look) { StatsAhead.inks(top.map { it.key }, top.map { it.color }, look) }
    }
    return rememberInks(top.map { it.key })
}

/** The color of the sky: the game played most, or the page's own. */
internal fun leadOf(scene: StatView, inks: Map<String, Color>): Color = scene.hills.firstOrNull()?.let { inks[it.key] ?: it.color } ?: Palette.Sky

/** The hills of [scene]'s games; where nothing was played the land lies still. [focus] is outlined, a tap on one goes to [tap]. */
@Composable
internal fun StatsPicture(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>, small: Boolean, ground: Land, modifier: Modifier = Modifier, sheet: Boolean = false, focus: String? = null, tap: (Int) -> Unit = {}) {
    val land = ground.lit(leadOf(scene, inks))
    val quiet = scene.hills.isEmpty()
    // One ground under both, or its color would jump where one takes over.
    val light = groundLight(land.lead)
    var last by remember { mutableStateOf(quiet) }
    var on by remember { mutableStateOf(quiet) }
    if (on != quiet) { last = on; on = quiet }
    val gone = remember(quiet) { Animatable(if (last == quiet || sheet || Motion.still) 1f else 0f) }
    LaunchedEffect(quiet) {
        gone.animateTo(1f, tween(260))
        last = quiet
    }
    val away = LocalGone.current
    // Where somebody asked for less motion here. Android's own animations being off still lets the hills come softly.
    val calm = Motion.style == AnimationStyle.Off || io.github.zahakj.tandem.data.Store.settings.reduceMotion
    Box(modifier) {
        for (k in listOf(last, quiet).distinct()) key(k) {
            val part = Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                // For a list the land goes last, under the art, and is back first: the foot of the sky is never bare.
                alpha = (if (k != quiet) 1f - gone.value else 1f) * (1f - soft((away() - 0.8f) / 0.2f))
            }
            if (k) QuietLand(land, part, light) { if (k == quiet) gone.value else 1f }
            else HillsView(scene.hills, inks, arts, focus, small, land, part, still = sheet || calm, paged = scene.page != null && !sheet, light = light, tap = tap)
        }
    }
}

/** Where nothing was played: low, still hills far off, and the ground. */
@Composable
private fun QuietLand(land: Land, modifier: Modifier, light: State<Color>, seen: () -> Float) {
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val sky = Palette.Sky
    val earth by light
    val rtl = isRtl
    val path = remember { Path() }
    Box(modifier.testTag("stats-quiet").drawBehind {
        val base = size.height - land.deep.toPx()
        // The hills come softly over what goes; the ground is the same under both and stays.
        farHills(land, base, sky, deep, path, rtl, 1f, seen())
        ground(land, base, earth, deep, path, rtl)
    })
}

