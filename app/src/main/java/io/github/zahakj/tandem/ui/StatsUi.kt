package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.runtime.State
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameShot
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Daypart
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayStatus
import io.github.zahakj.tandem.data.StatLead
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatsStories
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.everPlayed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle

/*
 * Stats: your play as a range of hills, one per game, as tall as the hours. This week, this month and this year
 * are each one picture and one sentence over the list of what stands in it; Library is your games by where you are
 * with them. One step in (A on a status, or Y) are a status's games, all time, the systems and the last 30 days.
 * data/StatsStory.kt owns the spans and decides every claim the sentences make. The sessions themselves, their
 * editing and the CSV files are the Journal's. Like Play next it is a page over the home, driven by its own state.
 */

/** One thing that stands in the picture and in the list. */
internal class Hill(
    val key: String, val name: String, val amount: Long, val value: String, val sub: String,
    /** Its game, for its picture and its colour; or the colour itself. */
    val game: Game? = null, val color: Color? = null,
    val act: (() -> Unit)? = null,
)

/** What a view of Stats shows. */
internal class StatView(
    val title: String, val line: String, val hills: List<Hill>, val facts: List<Pair<String, String>>,
    val kind: Kind = Kind.Hills,
    /** What A does on a row, as its hint says it. */
    val hint: String? = null,
    /** Said when there are no hills at all. */
    val none: String = "",
    /** A day at a time (the last 30 days): each bar's amount, oldest first. */
    val bars: List<Long> = emptyList(),
) {
    enum class Kind { Hills, Games, Days }
}

/** What Stats draws from. Hidden games stay out of it while they are hidden. */
object StatsData {
    var version by mutableIntStateOf(0)
        private set
    internal var sessions: List<PlaySession> = emptyList()
    internal var games: List<Game> = emptyList()
    internal var byKey: Map<String, Game> = emptyMap()
    internal var today: LocalDate = LocalDate.now()

    fun gather() {
        JournalData.gather()
        sessions = JournalData.sessions()
        games = Libraries.games.filter { Privacy.canShow(it) }
        byKey = Libraries.games.associateBy { it.key }
        today = JournalData.today
        version++
    }
}

object StatsUi {
    enum class Tab { Week, Month, Year, Library }

    /** One step in from the tabs. */
    sealed interface Step {
        data object All : Step
        data object Systems : Step
        data object Days : Step
        data class Status(val id: String) : Step
    }

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The Journal opened from a row stands over it; B there comes back here. */
    val showing: Boolean get() = open && !away && !JournalUi.open
    private var origin: Route? = null

    var tab by mutableStateOf(Tab.Week)
        private set
    var step by mutableStateOf<Step?>(null)
        private set
    var row by mutableIntStateOf(ROW_LIST)
        private set
    var at by mutableIntStateOf(0)
        private set
    /** On one screen: the list is up over the lower part. */
    var deck by mutableStateOf(false)
        private set
    private var kept = 0

    const val ROW_VIEW = 0
    const val ROW_LIST = 1
    internal const val TOP = "top"
    internal const val UNSORTED = "unsorted"

    internal var ctx: Context? = null
    /** The scene in view, as the page last made it: what the keys move in. */
    internal var scene: StatView? = null

    private val size: Int get() = scene?.hills?.size ?: 0
    internal val hill: Hill? get() = if (row == ROW_LIST) scene?.hills?.getOrNull(at) else null

    fun show(to: Tab? = null) {
        if (open) { away = false; return }
        StatsData.gather()
        tab = to ?: Tab.Week; step = null; row = ROW_LIST; at = 0; deck = false
        scene = null
        origin = Nav.route
        away = false
        open = true
        Sounds.page()
    }

    fun close() {
        if (!open) return
        open = false; away = false; origin = null
    }

    internal fun routeIs(route: Route) {
        if (open && away && route == origin) away = false
    }

    internal fun made(s: StatView) {
        scene = s
        at = at.coerceIn(0, (s.hills.size - 1).coerceAtLeast(0))
        if (s.hills.isEmpty() && step == null) row = ROW_VIEW
    }

    private fun rtl() = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    fun pickTab(t: Tab) {
        if (t == tab && step == null) return
        tab = t; step = null; at = 0
        Sounds.select()
    }

    fun goTo(i: Int) {
        if (i !in 0 until size) return
        if (row == ROW_LIST && at == i) { act(); return }
        row = ROW_LIST; at = i
        Sounds.move()
    }

    internal fun stepIn(s: Step) {
        kept = if (step == null) at else kept
        step = s; at = 0; row = ROW_LIST
        Sounds.select()
    }

    /** A: what the row in view opens. */
    fun act() {
        val a = hill?.act ?: run { Sounds.error(); return }
        a()
    }

    internal fun play(g: Game) {
        val c = ctx ?: return
        Launcher.launch(Host.activity ?: c, g)
    }

    /** Y: the other ways to look at it, and the picture as a file. */
    fun more() {
        Sounds.select()
        ChoicePicker.open(
            choice(
                Tx.s(R.string.trophies_more), Glyph.Chart, Palette.Sky, Tx.s(R.string.story_more_help),
                listOf("all" to Tx.s(R.string.story_all), "systems" to Tx.s(R.string.stats_by_system), "days" to Tx.s(R.string.story_days), "save" to Tx.s(R.string.story_save)), "",
                en = "More",
            ) { id ->
                when (id) {
                    "all" -> stepIn(Step.All)
                    "systems" -> stepIn(Step.Systems)
                    "days" -> stepIn(Step.Days)
                    "save" -> savePicture()
                }
            },
        )
    }

    /** The top screen as it stands, as a picture in ROMs/screenshots, where the Gallery finds it. */
    /** The picture saved last, for the tests to look at. */
    internal var saved: File? = null

    private fun savePicture() {
        val take = SwapFx.capturers[ScreenSlot.Top] ?: run { Toasts.show(Tx.s(R.string.story_save_failed)); return }
        CoroutineScope(Dispatchers.Main).launch {
            // The menu has to be gone from the picture first.
            kotlinx.coroutines.delay(400)
            val ok = runCatching {
                val b = take().asAndroidBitmap()
                withContext(Dispatchers.IO) {
                    val dir = File(android.os.Environment.getExternalStorageDirectory(), "ROMs/screenshots").apply { mkdirs() }
                    val f = File(dir, GameShot.fileName("Tandem Stats", LocalDateTime.now())) // tx-ok: a file's name
                    f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.also { if (it) saved = f }
                }
            }.onFailure { android.util.Log.w("Tandem", "stats picture", it) }.getOrDefault(false)
            Toasts.show(Tx.s(if (ok) R.string.story_saved else R.string.story_save_failed))
        }
    }

    /** The places along the strip: Play next, the Journal, Trophies, this one. */
    fun goPlace(i: Int) {
        when (i) {
            0 -> { Sounds.select(); close(); PlayNextUi.show() }
            1 -> { close(); JournalUi.show() }
            2 -> { close(); TrophiesUi.show() }
        }
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && StatusSorter.queue == null

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) pad(if (rtl()) -dx else dx, dy); return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; if (row == ROW_VIEW) Sounds.select() else act() }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        // On one screen the page turns through the tabs; up or down brings the list.
        if (ScreenRoles.alone && !deck) {
            if (dy != 0) { deck = true; Sounds.move() } else if (step == null) Tab.entries.getOrNull(tab.ordinal + dx)?.let { pickTab(it) }
            return
        }
        when (row) {
            ROW_VIEW -> when {
                dx != 0 -> Tab.entries.getOrNull(tab.ordinal + dx)?.let { pickTab(it) }
                dy > 0 && size > 0 -> { row = ROW_LIST; Sounds.move() }
            }
            else -> when {
                dy < 0 && at == 0 -> if (step == null) { row = ROW_VIEW; Sounds.move() }
                dy != 0 -> { val to = at + dy; if (to in 0 until size) { at = to; Sounds.move() } }
            }
        }
    }

    fun back() {
        Sounds.back()
        when {
            step != null -> { step = null; at = kept; row = ROW_LIST }
            deck && ScreenRoles.alone -> deck = false
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        when (b) {
            Button.R1 -> goPlace(0)
            Button.L1 -> goPlace(2)
            Button.Y -> more()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

// ---------------------------------------------------------------------------------------------------- the words

/** Stats in words. Whether a thing is "most" or only "ahead" is data/StatsStory.kt's to say. */
internal object StatsText {
    fun tab(t: StatsUi.Tab): String = Tx.s(when (t) { StatsUi.Tab.Week -> R.string.story_tab_week; StatsUi.Tab.Month -> R.string.story_tab_month; StatsUi.Tab.Year -> R.string.story_tab_year; StatsUi.Tab.Library -> R.string.story_tab_library })

    private fun pair(a: String, b: String) = Tx.s(R.string.story_pair, a, b)

    /** "6 h 20 min across 4 games. Coral Quest most of all.": only what [lead] allows. */
    fun line(seconds: Long, n: Int, lead: StatLead, name: String, systems: Boolean = false): String {
        val time = formatPlayLong(seconds)
        if (lead == StatLead.All) return Tx.s(if (systems) R.string.story_all_on else R.string.story_all_in, time, name)
        val across = Tx.p(if (systems) R.plurals.story_across_systems else R.plurals.story_across, n, time, n)
        return when (lead) {
            StatLead.Most -> across + " " + Tx.s(if (systems) R.string.story_most_on else R.string.story_most, name)
            StatLead.Ahead -> across + " " + Tx.s(R.string.story_ahead, name)
            else -> across
        }
    }

    private fun gameHill(key: String, seconds: Long, sub: String, act: (() -> Unit)?) =
        Hill(key, sessionTitle(key, StatsData.byKey[key]), seconds, formatPlayLong(seconds), sub, game = StatsData.byKey[key], act = act)

    fun span(span: StatSpan): StatView {
        val zone = JournalData.zone
        val st = StatsStories.of(StatsData.sessions, span, StatsData.today, zone, JournalData.first)
        val hills = st.hills.map { h -> gameHill(h.key, h.seconds, Tx.p(R.plurals.stats_sessions_count, h.sessions, h.sessions)) { JournalUi.showGame(h.key) } }
        val title = when (span) { StatSpan.Week -> Tx.s(R.string.story_week); StatSpan.Month -> Tx.s(R.string.story_month); StatSpan.Year -> Tx.s(R.string.story_year, StatsData.today.year) }
        val none = Tx.s(when (span) { StatSpan.Week -> R.string.story_none_week; StatSpan.Month -> R.string.story_none_month; StatSpan.Year -> R.string.story_none_year })
        val facts = ArrayList<Pair<String, String>>()
        st.longest?.let { s ->
            val day = StatsStories.dayOf(s.s, zone)
            val on = if (span == StatSpan.Week) day.dayOfWeek.getDisplayName(TextStyle.FULL, Lang.locale) else Dates.main(day, DateKind.WidgetDayMonth)
            facts += Tx.s(R.string.story_longest) to pair(formatPlayLong(s.d), on)
        }
        val busiest = st.busiest.takeIf { span == StatSpan.Year }
        val part = st.daypart
        when {
            busiest != null -> facts += Tx.s(R.string.story_busiest) to pair(busiest.first.getDisplayName(TextStyle.FULL_STANDALONE, Lang.locale), formatPlayLong(busiest.second))
            part != null -> facts += Tx.s(R.string.story_daypart) to Tx.s(when (part) { Daypart.Morning -> R.string.story_daypart_morning; Daypart.Afternoon -> R.string.story_daypart_afternoon; Daypart.Evening -> R.string.story_daypart_evening; Daypart.Night -> R.string.story_daypart_night })
            st.days > 0 -> facts += Tx.s(R.string.story_days_played) to st.days.toString()
        }
        val line = if (hills.isEmpty()) none else line(st.seconds, hills.size, st.lead, hills[0].name)
        return StatView(title, line, hills, facts, hint = Tx.s(R.string.journal_hint_open), none = none)
    }

    /** Everything ever played, imported time included: by what each game says of itself. */
    fun all(): StatView {
        val timed = StatsData.games.filter { it.meta.playSeconds > 0 }
        // A game that is gone but whose history was kept still stands, by its sessions: the total is the one the Journal and Trophies say.
        val gone = StatsData.sessions.filter { it.k !in StatsData.byKey }.groupBy { it.k }.map { (k, s) -> Hill(k, sessionTitle(k, null), s.sumOf { it.d }, formatPlayLong(s.sumOf { it.d }), Tx.p(R.plurals.stats_sessions_count, s.size, s.size)) }
        val hills = (timed.map { g -> Hill(g.key, g.title, g.meta.playSeconds, formatPlayLong(g.meta.playSeconds), g.platform.name, game = g) { StatsUi.play(g) } } + gone).sortedByDescending { it.amount }
        val none = Tx.s(R.string.stats_overview_empty)
        val line = if (hills.isEmpty()) none else line(hills.sumOf { it.amount }, hills.size, StatsStories.lead(hills.map { it.amount }), hills[0].name)
        return StatView(Tx.s(R.string.story_all), line, hills, emptyList(), hint = Tx.s(R.string.apps_upnext_play), none = none)
    }

    /** As [all], by system: a game that is gone counts for the system it was on, so both pages say the same time. */
    fun systems(): StatView {
        val played = StatsData.games.filter { it.meta.playSeconds > 0 }.map { Triple(it.platform.id, it.key, it.meta.playSeconds) } +
            StatsData.sessions.filter { it.k !in StatsData.byKey }.map { Triple(it.k.substringBefore('/'), it.k, it.d) }
        val names = StatsData.games.associate { it.platform.id to it.platform.name }
        val per = played.groupBy { it.first }.map { (id, l) -> Triple(id, l.sumOf { it.third }, l.distinctBy { it.second }.size) }.sortedByDescending { it.second }
        val hills = per.map { (id, s, n) -> Hill("sys:$id", names[id] ?: SmartFolders.systemName(id), s, formatPlayLong(s), Tx.p(R.plurals.story_games, n, n), color = SystemColors.of(id)) }
        val none = Tx.s(R.string.stats_overview_empty)
        val line = if (hills.isEmpty()) none else line(per.sumOf { it.second }, hills.size, StatsStories.lead(per.map { it.second }), hills[0].name, systems = true)
        return StatView(Tx.s(R.string.stats_by_system), line, hills, emptyList(), none = none)
    }

    fun days(): StatView {
        val zone = JournalData.zone
        val days = StatsStories.lastDays(StatsData.sessions, 30, StatsData.today, zone)
        val from = days.first().first
        val inRange = StatsData.sessions.filter { StatsStories.dayOf(it.s, zone).let { d -> d >= from && d <= StatsData.today } }
        val count = inRange.groupBy { StatsStories.dayOf(it.s, zone) }.mapValues { it.value.size }
        val played = days.filter { it.second > 0 }.asReversed()
        val hills = played.map { (d, s) ->
            Hill("day:$d", Dates.main(d, DateKind.RowDay), s, formatPlayLong(s), Tx.p(R.plurals.stats_sessions_count, count[d] ?: 0, count[d] ?: 0), color = Palette.Sky) {
                JournalUi.want(d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()); JournalUi.show()
            }
        }
        val total = played.sumOf { it.second }
        val none = Tx.s(R.string.story_none_days)
        val facts = if (inRange.isEmpty()) emptyList() else listOf(
            Tx.s(R.string.stats_tile_sessions) to inRange.size.toString(),
            Tx.s(R.string.story_average) to formatPlayLong(inRange.sumOf { it.d } / inRange.size),
        )
        return StatView(Tx.s(R.string.story_days), if (hills.isEmpty()) none else Tx.p(R.plurals.story_on_days, hills.size, formatPlayLong(total), hills.size), hills, facts, StatView.Kind.Days, Tx.s(R.string.journal_hint_open), none, days.map { it.second })
    }

    private class Shelf(val id: String, val name: String, val color: Color, val games: List<Game>, val sub: String, val caption: (Game) -> String)

    private fun shelves(): List<Shelf> {
        val games = StatsData.games
        val by = games.filter { it.meta.playStatus != null }.groupBy { it.meta.playStatus!! }
        fun of(s: GameStatus) = by[s].orEmpty()
        val playing = of(GameStatus.Playing).sortedByDescending { maxOf(it.meta.lastPlayed, it.meta.statusAt) }
        val backlog = of(GameStatus.Backlog).sortedBy { it.meta.statusAt }
        val beaten = (of(GameStatus.Finished) + of(GameStatus.Completed)).sortedByDescending { it.meta.finishedAt }
        val top = games.filter { it.myRating != null }.sortedWith(compareByDescending<Game> { it.myRating }.thenBy { it.title }).take(20)
        fun shelf(s: GameStatus, name: String, list: List<Game>, sub: String) = Shelf(s.id, name, s.color, list, sub) { shelfCaption(it, s) }
        return (listOf(
            shelf(GameStatus.Playing, GameStatus.Playing.label, playing, playing.firstOrNull()?.let { Tx.s(R.string.stats_library_playing_latest, brief(it.title)) }.orEmpty()),
            shelf(GameStatus.Backlog, GameStatus.Backlog.label, backlog, ""),
            shelf(GameStatus.Finished, Tx.s(R.string.stats_library_shelf_beaten), beaten, ""),
            shelf(GameStatus.Shelved, GameStatus.Shelved.label, of(GameStatus.Shelved).sortedByDescending { it.meta.statusAt }, ""),
            shelf(GameStatus.Endless, GameStatus.Endless.label, of(GameStatus.Endless).sortedByDescending { it.meta.playSeconds }, ""),
        ) + OwnStore.data.statuses.map { s ->
            Shelf(s.id, s.name, s.color, games.filter { it.meta.status == s.id }.sortedByDescending { it.meta.statusAt }, "") { if (it.meta.playSeconds >= 60) formatPlayLong(it.meta.playSeconds) else s.name }
        } + Shelf(StatsUi.TOP, Tx.s(R.string.stats_library_shelf_top), Palette.Butter, top, "") { g -> g.myRating?.let { "★ ${RatingUi.stars(it)}" }.orEmpty() }).filter { it.games.isNotEmpty() }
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
        val hills = all.map { s -> Hill(s.id, s.name, s.games.size.toLong(), Tx.p(R.plurals.story_games, s.games.size, s.games.size), s.sub, color = s.color) { StatsUi.stepIn(StatsUi.Step.Status(s.id)) } }.toMutableList()
        val unsorted = games.count { it.meta.status == null && it.meta.everPlayed }
        // Games played that have no status yet: A sorts them, one at a time.
        if (unsorted > 0) hills += Hill(StatsUi.UNSORTED, Tx.s(R.string.story_unsorted), unsorted.toLong(), Tx.p(R.plurals.story_games, unsorted, unsorted), Tx.s(R.string.story_unsorted_sub), color = Palette.Lavender) { Sounds.select(); StatusSorter.open() }
        val with = games.count { it.meta.playStatus != null }
        val none = Tx.s(R.string.stats_library_empty)
        val backlog = games.filter { it.meta.playStatus == GameStatus.Backlog }
        val line = if (with == 0) none else listOfNotNull(Tx.p(R.plurals.story_library_line, with, with), backlogLeft(backlog)?.let { Tx.s(R.string.story_sentence, it) }).joinToString(" ")
        val beaten = games.filter { it.meta.playStatus?.beaten == true }
        val year = StatsData.today.year
        val thisYear = beaten.count { it.meta.finishedAt > 0 && StatsStories.dayOf(it.meta.finishedAt, JournalData.zone).year == year }
        val done = beaten.count { it.meta.playStatus == GameStatus.Completed }
        val facts = if (beaten.isEmpty()) emptyList() else listOf(
            Tx.s(R.string.story_finished_year) to thisYear.toString(),
            GameStatus.Completed.label to Tx.s(R.string.story_completed_of, done, beaten.size),
        )
        return StatView(Tx.s(R.string.story_library), line, hills, facts, hint = Tx.s(R.string.journal_hint_open), none = none)
    }

    /** A status's games, one step in: each with what its shelf says of it. */
    fun status(id: String): StatView {
        val s = shelves().firstOrNull { it.id == id } ?: return StatView("", "", emptyList(), emptyList(), StatView.Kind.Games)
        val hills = s.games.map { g -> Hill(g.key, g.title, g.meta.playSeconds, if (g.meta.playSeconds >= 60) formatPlayLong(g.meta.playSeconds) else "", s.caption(g), game = g, color = s.color) { StatsUi.play(g) } }
        return StatView(s.name, Tx.p(R.plurals.story_games, hills.size, hills.size), hills, emptyList(), StatView.Kind.Games, Tx.s(R.string.apps_upnext_play))
    }

    fun scene(tab: StatsUi.Tab, step: StatsUi.Step?): StatView = when (step) {
        StatsUi.Step.All -> all()
        StatsUi.Step.Systems -> systems()
        StatsUi.Step.Days -> days()
        is StatsUi.Step.Status -> status(step.id)
        null -> when (tab) {
            StatsUi.Tab.Week -> span(StatSpan.Week)
            StatsUi.Tab.Month -> span(StatSpan.Month)
            StatsUi.Tab.Year -> span(StatSpan.Year)
            StatsUi.Tab.Library -> library()
        }
    }
}

// ---------------------------------------------------------------------------------------------------- the page

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun StatsHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        StatsUi.ctx = ctx
        onDispose { if (StatsUi.ctx === ctx) StatsUi.ctx = null }
    }
    val open = StatsUi.open
    val showing = StatsUi.showing
    val sessions = HomeStore.sessions
    val meta = Store.meta
    val libs = Libraries.all
    val view = Privacy.view
    val own = OwnStore.data
    LaunchedEffect(open, sessions, meta, libs, view, own) { if (open) StatsData.gather() }
    BackHandler(showing && !Nav.overlayOpen && StatusSorter.queue == null) { StatsUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> StatsUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { StatsUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize()) {
        StatsPage()
    }
    // Sorting the played games with no status, over the page.
    StatusSorterPopup()
}

/** The scene in view, made again when what it draws from changes; the keys move in the one last made. */
@Composable
internal fun statsScene(): StatView {
    val tab = StatsUi.tab
    val step = StatsUi.step
    val v = StatsData.version
    val lang = Lang.revision.intValue
    val s = remember(tab, step, v, lang) { StatsText.scene(tab, step) }
    StatsUi.made(s)
    return s
}

private val hillInks = listOf(Color(0xFF7CC4FF), Color(0xFF7DE8C3), Color(0xFFFFB38A), Color(0xFFFFE08A), Color(0xFFC3A6FF), Color(0xFFFF9EC4))

/** A hill's colour: its own, its game's cover's, or one of a few by where it stands. */
@Composable
private fun hillInk(h: Hill, i: Int): Color {
    val ctx = LocalContext.current
    return h.color ?: h.game?.let { CoverColors.of(ctx, it) }?.let { tone(it, Palette.Sky) } ?: hillInks[i % hillInks.size]
}

@Composable
private fun StatsPage() {
    val single = ScreenRoles.alone
    val scene = statsScene()
    val rtl = isRtl
    Box(Modifier.fillMaxSize().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("stats")) {
        val shown = scene.hills.take(StatsStories.NAMED)
        val inks = shown.mapIndexed { i, h -> hillInk(h, i) }
        val lead = inks.firstOrNull() ?: Palette.Sky
        val pick = StatsUi.hill
        val game = pick?.game?.takeIf { scene.kind == StatView.Kind.Games }
        // How far the title and its sentence reach as they stand now, along from the leading edge and down, for the hills' names to keep clear of.
        val words = remember { mutableStateOf(Offset.Zero) }
        if (game != null) {
            key(game.key) { HeroArt(game, Modifier.fillMaxSize(), video = false) }
            Box(Modifier.fillMaxSize().dayShade(Palette.NightDeep, rtl))
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = maxWidth
                val h = maxHeight
                val peaks = remember(scene) { peaks(shown.map { it.amount }) }
                Range(scene, peaks, inks, lead, rtl, if (StatsUi.row == StatsUi.ROW_LIST) StatsUi.at else -1)
                // Each named hill's name and amount over its top.
                if (scene.kind == StatView.Kind.Hills && !(single && StatsUi.deck)) HillLabels(shown, peaks, inks, if (StatsUi.row == StatsUi.ROW_LIST) pick?.key else null, words, w, h)
            }
        }

        Row(Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = 26.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).background(Palette.Sky, CircleShape), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Stats, Palette.NightDeep, Modifier.size(17.dp), cut = Palette.Sky) }
            Text(Tx.s(R.string.apps_stats_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        val covered = single && StatsUi.deck
        if (!covered) {
            val title = game?.title ?: scene.title
            val line = if (game != null) pick?.sub.orEmpty() else scene.line
            val ink = if (game != null) tone(CoverColors.of(LocalContext.current, game), Palette.Sky) else Palette.Sky
            Column(
                Modifier.align(Alignment.TopStart).padding(start = 56.dp, top = 76.dp, end = 56.dp).widthIn(max = if (game != null || scene.hills.isEmpty()) 520.dp else 300.dp)
                    .onGloballyPositioned { c -> val b = c.boundsInParent(); val along = if (rtl) (c.parentLayoutCoordinates?.size?.width ?: 0) - b.left else b.right; if (words.value.x != along || words.value.y != b.bottom) words.value = Offset(along, b.bottom) },
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game != null) Text(scene.title, color = Palette.Sky, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, style = LocalTextStyle.current.forNames())
                LitTitle(title, ink, "stats-title", if (title.length > 14) 38.sp else 52.sp)
                Text(
                    line, color = Palette.Text, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("stats-line"),
                    // A sentence of Tandem's goes the way of the language, whatever button it starts with.
                    style = balanced().let { if (game != null) it.forNames() else it }.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f)),
                )
            }
            if (scene.hills.isEmpty()) Box(Modifier.align(Alignment.CenterEnd).padding(horizontal = 150.dp)) { Pip(96.dp, mood = 1) }
        }
        if (single) {
            if (!StatsUi.deck) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { StatsHints(scene) }
            AnimatedVisibility(StatsUi.deck, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(120))) {
                StatsDeck(Modifier.fillMaxWidth().fillMaxHeight(0.72f), compact = true)
            }
        }
    }
}

/** A title in the light: white at the top into [ink], over the same words dark and a little lower with a tight glow. */
@Composable
internal fun LitTitle(text: String, ink: Color, tag: String, size: androidx.compose.ui.unit.TextUnit) {
    Box {
        val style = balanced().forNames()
        val line = size * 1.12f
        Text(
            text, color = Color.Black.copy(alpha = 0.55f), fontSize = size, lineHeight = line, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(y = 3.dp).clearAndSetSemantics { }, style = style.copy(shadow = Shadow(ink.copy(alpha = 0.6f), Offset.Zero, 9f)),
        )
        Text(
            text, fontSize = size, lineHeight = line, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag(tag),
            style = style.copy(brush = Brush.verticalGradient(0f to Color.White, 0.4f to lerp(Color.White, ink, 0.3f), 1f to ink)),
        )
    }
}

/** No two labels nearer than this, on any side. */
private val LABEL_GAP = 6.dp
/** The most of the width a name may take. */
private const val LABEL_WIDE = 0.15f

/** What a hill has over its top: its name and time, its time alone, or nothing. */
internal enum class LabelKind { Full, Time, None }

/** A hill's label: what it is, and where it stands from the leading edge and the top, in pixels. */
internal class LabelSpot(val kind: LabelKind, val x: Int, val y: Int, val wide: Int, val high: Int)

/**
 * What stands over each hill. A label stands only directly over its own top, so it always reads as that hill's.
 * The chosen hill always has its name and time, aside of the title's words if they are in its way. Of the others, largest first, one has its name and time where
 * that keeps [gap] from every label already standing, from the title's words ([reach]: how far along and down
 * they go) and from the screen's edge; where it does not, its time alone; where that does not either, nothing:
 * the list has it all, and the highlight brings the name up.
 * [full] and [time] are the sizes of the two labels, [cx] and [top] the hills' tops.
 */
internal fun labelSpots(
    amounts: List<Long>, cx: List<Int>, top: List<Int>, full: List<IntSize>, time: List<IntSize>,
    picked: Int, w: Int, reach: Offset, gap: Int, edge: Int, lift: Int,
): List<LabelSpot> {
    val out = arrayOfNulls<LabelSpot>(amounts.size)
    fun near(a: LabelSpot, x: Int, y: Int, s: IntSize) = x < a.x + a.wide + gap && a.x < x + s.width + gap && y < a.y + a.high + gap && a.y < y + s.height + gap
    fun spot(i: Int, kind: LabelKind, s: IntSize, must: Boolean): LabelSpot? {
        val y = top[i] - lift - s.height
        var x = cx[i] - s.width / 2
        if (must) {
            // Aside of the title's words if they are in its way, never so far that its top is not under it.
            if (x < reach.x + gap && y < reach.y + gap) x = minOf(reach.x.toInt() + gap, cx[i] - edge)
            return LabelSpot(kind, x.coerceIn(edge, maxOf(edge, w - s.width - edge)), maxOf(y, edge), s.width, s.height)
        }
        if (x < edge || x + s.width > w - edge || y < edge) return null
        if (x < reach.x + gap && y < reach.y + gap) return null
        if (out.any { it != null && it.kind != LabelKind.None && near(it, x, y, s) }) return null
        return LabelSpot(kind, x, y, s.width, s.height)
    }
    if (picked in amounts.indices) out[picked] = spot(picked, LabelKind.Full, full[picked], must = true)
    for (i in amounts.indices.sortedByDescending { amounts[it] }) {
        if (out[i] != null) continue
        out[i] = spot(i, LabelKind.Full, full[i], false) ?: spot(i, LabelKind.Time, time[i], false) ?: LabelSpot(LabelKind.None, 0, 0, 0, 0)
    }
    return out.map { it!! }
}

/** The labels over the hills ([labelSpots]), on a page [w] by [h]. */
@Composable
private fun HillLabels(shown: List<Hill>, peaks: List<Peak>, inks: List<Color>, picked: String?, words: State<Offset>, w: Dp, h: Dp) {
    val deep = Palette.NightDeep
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val shade = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 2f), 8f)
    val nameStyle = balanced().forNames().copy(shadow = shade, color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    val timeStyle = LocalTextStyle.current.copy(shadow = shade, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black)
    val padX = 5.dp
    val padY = 1.dp
    val wPx = with(density) { w.roundToPx() }
    val hPx = with(density) { h.roundToPx() }
    val reach = words.value
    val spots = remember(shown, peaks, picked, wPx, hPx, reach, nameStyle, timeStyle) {
        with(density) {
            val px = padX.roundToPx() * 2
            val py = padY.roundToPx() * 2
            val most = (wPx * LABEL_WIDE).toInt()
            val times = shown.map { measurer.measure(it.value, timeStyle, maxLines = 1, softWrap = false).size }
            val names = shown.map { measurer.measure(it.name, nameStyle, overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(maxWidth = most - px)).size }
            labelSpots(
                shown.map { it.amount }, peaks.map { (wPx * it.cx).toInt() }, peaks.map { (hPx * it.top).toInt() },
                shown.indices.map { IntSize(maxOf(names[it].width, times[it].width) + px, names[it].height + times[it].height + py) }, times.map { IntSize(it.width + px, it.height + py) },
                shown.indexOfFirst { it.key == picked }, wPx, reach, LABEL_GAP.roundToPx(), 8.dp.roundToPx(), 4.dp.roundToPx(),
            )
        }
    }
    for ((i, hill) in shown.withIndex()) {
        val at = spots.getOrNull(i) ?: continue
        if (at.kind == LabelKind.None) continue
        val on = picked == null || picked == hill.key
        Column(
            // From the leading edge: the layout turns it round for right to left by itself. The night gathered behind
            // the words: a hill's edge or the white line round the chosen one passes behind them.
            Modifier.offset { IntOffset(at.x, at.y) }.testTag(if (at.kind == LabelKind.Full) "stats-hill-$i" else "stats-time-$i").drawBehind {
                scale(1f, size.height / size.width) {
                    drawCircle(Brush.radialGradient(0f to deep.copy(alpha = 0.5f), 0.55f to deep.copy(alpha = 0.34f), 1f to deep.copy(alpha = 0f), center = center, radius = size.width * 0.66f), radius = size.width * 0.66f)
                }
            }.padding(horizontal = padX, vertical = padY),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (at.kind == LabelKind.Full) Text(hill.name, Modifier.widthIn(max = with(density) { (at.wide - padX.roundToPx() * 2).toDp() }), maxLines = 2, overflow = TextOverflow.Ellipsis, style = nameStyle.copy(color = Color.White.copy(alpha = if (on) 1f else 0.82f)))
            Text(hill.value, color = lerp(inks[i], Color.White, 0.35f).copy(alpha = if (on) 1f else 0.9f), maxLines = 1, softWrap = false, style = timeStyle)
        }
    }
}

/** A little of the page's light from the far top corner. */
private fun Modifier.drawBehindGlow(ink: Color, rtl: Boolean): Modifier = drawBehind {
    drawRect(Brush.radialGradient(listOf(lerp(Palette.NightDeep, ink, 0.26f), Palette.NightDeep.copy(alpha = 0f)), center = Offset(if (rtl) size.width * 0.12f else size.width * 0.88f, 0f), radius = size.width * 0.85f))
}

// The range, in parts of the screen: where it begins and how wide it is, and where the hills stand. It begins further
// along when a tall hill would otherwise carry its name into the title's words.
private const val RANGE_FROM = 0.31f
private const val RANGE_SPAN = 0.64f
private const val RANGE_FROM_TIGHT = 0.43f
private const val RANGE_SPAN_TIGHT = 0.54f
private const val RANGE_BASE = 0.86f
private const val RANGE_END = 0.975f
/** How far the title and its sentence reach, along and down. */
private const val WORDS_ALONG = 0.43f
private const val WORDS_DOWN = 0.46f

/**
 * Where a hill stands, in parts of the width and the height: its middle counted from the leading edge, its top,
 * its height and width, and the room its name has.
 */
internal class Peak(val cx: Float, val top: Float, val high: Float, val wide: Float, val label: Float)

/** The hills for [amounts], in their order: the largest in the middle, the others by turns to either side of it. */
internal fun peaks(amounts: List<Long>): List<Peak> {
    val n = amounts.size
    if (n == 0) return emptyList()
    val max = amounts.max().coerceAtLeast(1)
    val byRank = amounts.indices.sortedByDescending { amounts[it] }
    val places = StatsStories.places(n)
    val place = IntArray(n).also { for ((rank, i) in byRank.withIndex()) it[i] = places[rank] }
    val slots = n.coerceAtLeast(3)
    // Fewer than three stand in the middle of the range, not at its edge.
    val shift = (slots - n) / 2f
    fun high(i: Int) = 0.14f + 0.43f * (amounts[i].toFloat() / max).coerceIn(0f, 1f)
    fun wide(i: Int) = 0.13f + high(i) * 0.36f
    // The last hill's foot stays inside the screen: the middles are spread between the first one's and where that leaves the last.
    val last = amounts.indices.maxByOrNull { place[it] } ?: 0
    fun at(from: Float, span: Float, roomy: Float): List<Peak> {
        val first = from + 0.5f * span / slots
        val end = minOf(from + span - 0.5f * span / slots, RANGE_END - wide(last) / 2)
        val gap = (end - first) / (slots - 1)
        return amounts.indices.map { i ->
            val cx = first + (place[i] + shift) * gap
            Peak(cx, RANGE_BASE - high(i), high(i), wide(i), LABEL_WIDE)
        }
    }
    val open = at(RANGE_FROM, RANGE_SPAN, 1.35f)
    return if (open.none { it.cx - it.label / 2 < WORDS_ALONG && it.top - 0.1f < WORDS_DOWN }) open else at(RANGE_FROM_TIGHT, RANGE_SPAN_TIGHT, 1f)
}

/** The sky, the hills and the ground. The tallest is drawn first, so the lower ones stand before it. */
@Composable
private fun Range(scene: StatView, peaks: List<Peak>, inks: List<Color>, lead: Color, rtl: Boolean, picked: Int) {
    val deep = Palette.NightDeep
    val rest = (scene.hills.size - peaks.size).coerceAtLeast(0)
    val tallest = peaks.minByOrNull { it.top }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to deep, 0.5f to lerp(deep, lead, 0.3f), 1f to lerp(deep, lead, 0.62f)))
        // The same few stars every time: a count of steps, no chance in it.
        for (i in 0 until 60) drawCircle(Color.White.copy(alpha = 0.2f + (i % 5) * 0.11f), (1f + (i % 3) * 0.6f) * density, Offset(((i * 7919 + 13) % 1000) / 1000f * w, ((i * 5519 + 311) % 1000) / 1000f * h * 0.55f))
        // The light stands behind the tallest of them.
        val sunAt = tallest?.cx ?: 0.74f
        val sun = Offset(w * (if (rtl) 1f - sunAt else sunAt), h * ((tallest?.top ?: 0.3f) + 0.04f).coerceAtMost(0.4f))
        drawCircle(Brush.radialGradient(listOf(lerp(lead, Color.White, 0.5f).copy(alpha = 0.55f), lead.copy(alpha = 0f)), sun, w * 0.3f), w * 0.3f, sun)
        val base = h * (RANGE_BASE + 0.04f)
        if (scene.kind == StatView.Kind.Days) {
            // A day a small hill, the oldest first, as high as that day's play; a day without is level ground.
            val max = scene.bars.maxOrNull()?.coerceAtLeast(1) ?: 1
            val n = scene.bars.size
            val from = RANGE_FROM + 0.05f
            val step = (RANGE_END - 0.05f - from) / (n - 1).coerceAtLeast(1)
            val half = w * step * 3.2f
            // The highest first, so a lower day stands before its neighbour.
            for (i in scene.bars.indices.sortedByDescending { scene.bars[it] }) {
                val v = scene.bars[i]
                if (v <= 0) continue
                val cx = w * (from + i * step).let { if (rtl) 1f - it else it }
                val high = h * (0.05f + 0.16f * v / max)
                val p = Path().apply { moveTo(cx - half, base); lineTo(cx - half * 0.22f, base - high * 0.7f); lineTo(cx, base - high); lineTo(cx + half * 0.26f, base - high * 0.66f); lineTo(cx + half, base); close() }
                drawPath(p, Brush.verticalGradient(listOf(lerp(lead, Color.White, 0.3f), lerp(lead, deep, 0.72f)), base - high, base))
                drawPath(p, deep.copy(alpha = 0.4f), style = Stroke(1.2f * density))
            }
        } else {
            // The tallest first, so the lower ones stand before it.
            for (i in peaks.indices.sortedBy { peaks[it].top }) {
                val g = peaks[i]
                val cx = w * (if (rtl) 1f - g.cx else g.cx)
                val top = h * g.top
                val high = h * g.high
                val wide = w * g.wide
                val ink = inks[i]
                val p = Path().apply {
                    moveTo(cx - wide / 2, base); lineTo(cx - wide * 0.2f, top + high * 0.42f); lineTo(cx - wide * 0.11f, top + high * 0.3f); lineTo(cx, top)
                    lineTo(cx + wide * 0.13f, top + high * 0.36f); lineTo(cx + wide * 0.24f, top + high * 0.44f); lineTo(cx + wide / 2, base); close()
                }
                drawPath(p, Brush.verticalGradient(0f to lerp(ink, Color.White, 0.2f), 0.45f to lerp(ink, deep, 0.38f), 1f to lerp(ink, deep, 0.74f), startY = top, endY = base))
                drawPath(p, if (i == picked) Color.White.copy(alpha = 0.9f) else deep.copy(alpha = 0.35f), style = Stroke(if (i == picked) 2f * density else 1.4f * density))
                // Snow on its top.
                drawPath(Path().apply { moveTo(cx, top); lineTo(cx - wide * 0.07f, top + high * 0.19f); lineTo(cx - wide * 0.02f, top + high * 0.14f); lineTo(cx + wide * 0.03f, top + high * 0.2f); lineTo(cx + wide * 0.07f, top + high * 0.19f); close() }, Color.White.copy(alpha = 0.85f))
            }
            // The rest stand together before them: low, unnamed, at most eight to be seen.
            val low = minOf(rest, 8)
            for (i in 0 until low) {
                val x = RANGE_FROM_TIGHT - 0.12f + (i + 0.5f) * (RANGE_SPAN + 0.08f) / low
                val cx = w * (if (rtl) 1f - x else x)
                val half = w * (RANGE_SPAN + 0.08f) / low * 0.72f
                val high = h * (0.07f + (i * 37 % 5) * 0.008f)
                val p = Path().apply { moveTo(cx - half, base); quadraticBezierTo(cx, base - high * 2, cx + half, base); close() }
                drawPath(p, lerp(deep, lead, 0.2f + (i % 3) * 0.05f))
            }
        }
        // The ground they stand on.
        val ground = Path().apply { moveTo(0f, h); lineTo(0f, h * 0.89f); quadraticBezierTo(w * 0.25f, h * 0.84f, w * 0.5f, h * 0.88f); quadraticBezierTo(w * 0.75f, h * 0.916f, w, h * 0.87f); lineTo(w, h); close() }
        drawPath(ground, lerp(deep, Color.Black, 0.35f))
    }
}

@Composable
internal fun RowScope.StatsHints(scene: StatView) {
    when {
        StatsUi.row == StatsUi.ROW_VIEW -> ButtonHint("◀▶", Tx.s(R.string.common_choose), Palette.Sky, tappable = false)
        StatsUi.hill?.act != null -> ButtonHint("A", if (StatsUi.hill?.key == StatsUi.UNSORTED) Tx.s(R.string.story_hint_sort) else scene.hint.orEmpty(), Palette.Mint)
    }
    ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

// ---------------------------------------------------------------------------------------------------- the other screen

/** The other screen: the places, the tabs (or where one step in leads), the list, two things worth saying, the hints. */
@Composable
fun StatsDeck(modifier: Modifier = Modifier, compact: Boolean = false) {
    val scene = statsScene()
    val rtl = isRtl
    Column(
        modifier.background(Palette.NightDeep).drawBehindGlow(Palette.Sky, rtl).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp).testTag("stats-deck"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        if (!compact) PlacesStrip(3) { StatsUi.goPlace(it) }
        val shape = RoundedCornerShape(17.dp)
        val tall = if (compact) 34.dp else 40.dp
        if (StatsUi.step == null) Row(
            Modifier.fillMaxWidth().height(tall).clip(shape).background(Palette.Card).border(2.dp, if (StatsUi.row == StatsUi.ROW_VIEW) Palette.Text else Color.Transparent, shape).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (t in StatsUi.Tab.entries) {
                val on = StatsUi.tab == t
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(13.dp)).background(if (on) Palette.Sky else Color.Transparent).clickable { StatsUi.pickTab(t) }.testTag("stats-tab-${t.name}"),
                    contentAlignment = Alignment.Center,
                ) { FitText(StatsText.tab(t), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (on) Palette.NightDeep else Palette.Text, minScale = 0.7f) }
            }
        } else Row(Modifier.fillMaxWidth().height(tall).clip(shape).background(Palette.Card).clickable { StatsUi.back() }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // One step in: where we are, and for a status the tab it belongs to.
            Box(Modifier.size(9.dp).background(Palette.Sky, CircleShape))
            Text(scene.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = Modifier.weight(1f).testTag("stats-step"))
            if (StatsUi.step is StatsUi.Step.Status) Text(StatsText.tab(StatsUi.tab), color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        val n = scene.hills.size
        val room = if (compact) 4 else if (scene.facts.isEmpty()) 6 else 5
        val at = StatsUi.at
        val start = (at - room / 2).coerceAtMost(n - room).coerceAtLeast(0)
        val max = scene.hills.maxOfOrNull { it.amount }?.coerceAtLeast(1) ?: 1
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
            // With nothing to list, the sentence on the page says so: once is enough. On one screen the page is under the list.
            if (n == 0 && compact) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(scene.none, color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.padding(horizontal = 30.dp).testTag("stats-none"))
            }
            for (i in start until minOf(n, start + room)) HillRow(scene.hills[i], i, max, i == at && StatsUi.row == StatsUi.ROW_LIST, i == at, Modifier.weight(1f))
            if (n > 0) repeat((room - (minOf(n, start + room) - start)).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
        if (scene.facts.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, value) in scene.facts) Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Palette.Card).padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 8.dp).testTag("stats-fact")) {
                Text(label, color = Palette.Muted, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, color = Palette.Text, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { StatsHints(scene) } }
    }
}

/** The room for a row's amount and the line under it. */
private val ROW_END = 118.dp

@Composable
private fun HillRow(h: Hill, i: Int, max: Long, focused: Boolean, here: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val ink = hillInk(h, i)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (here) Palette.CardHigh else Palette.Card).border(2.dp, if (focused) Palette.Text else Color.Transparent, shape).clickable { StatsUi.goTo(i) }
            .padding(horizontal = 8.dp, vertical = 3.dp).testTag("stats-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (h.game != null) Box(Modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(8.dp))) { DayArt(h.key) }
        else Box(Modifier.size(52.dp, 32.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(16.dp).background(ink, CircleShape)) }
        // A day is one line; a name may take two.
        Text(h.name, Modifier.weight(1f), color = Palette.Text, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = if (h.key.startsWith("day:")) 1 else 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        // How it stands beside the largest. The bar and the words after it have a column each, the same in every row.
        if (h.amount <= 0) Spacer(Modifier.weight(0.7f))
        else Box(Modifier.weight(0.7f).height(6.dp).testTag("stats-bar").clip(CircleShape).background(Palette.CardHigh.copy(alpha = if (here) 0.4f else 1f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((h.amount.toFloat() / max).coerceIn(0.02f, 1f)).background(lerp(ink, Color.White, 0.15f), CircleShape))
        }
        Column(Modifier.width(ROW_END), horizontalAlignment = Alignment.End) {
            if (h.value.isNotEmpty()) Text(h.value, color = Palette.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (h.sub.isNotEmpty()) Text(h.sub, color = Palette.Muted, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        }
    }
}
