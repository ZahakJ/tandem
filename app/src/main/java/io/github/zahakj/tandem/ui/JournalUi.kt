package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.JournalDay
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.JournalGame
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.TrophyTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Date

/*
 * Journal: a day is a page. The top screen shows one day (its date, how much was played, a note, and along the
 * bottom what happened in order: sessions, pictures taken, trophies earned) over the picture of the game played
 * most. The other screen has the month as a calendar, each played day wearing its game, with the day's sessions
 * under it; or the games by time played; or the sessions with a note. data/JournalDays.kt owns the days and what
 * is said of them. A on a session writes its note; Y has the rest: the session's length, day, merging and
 * deleting (PlaySessions.kt), the game's note and rating, clearing every session, and the CSV files.
 * Like Play next it is a page over the home, driven by its own state.
 */

/** What the Journal draws from. Hidden games stay out of it while they are hidden. */
object JournalData {
    var days by mutableStateOf<Map<LocalDate, JournalDay>>(emptyMap())
        private set
    var games by mutableStateOf<List<JournalGame>>(emptyList())
        private set
    /** The sessions with a note, the newest first. */
    var noted by mutableStateOf<List<PlaySession>>(emptyList())
        private set
    var seconds by mutableStateOf(0L)
        private set
    /** Everything played, with what has no session: the number Trophies and Stats count. */
    var total by mutableStateOf(0L)
        private set
    var pictures by mutableStateOf<Map<LocalDate, List<Shot>>>(emptyMap())
        private set
    var today: LocalDate = LocalDate.now()
        private set
    /** Today, and the day weeks begin on, from elsewhere: the picture tests' fixed ones. */
    internal var clock: (() -> LocalDate)? = null
    internal var weekStart: DayOfWeek? = null
    var earliest: LocalDate = today
        private set
    private var byKey: Map<String, Game> = emptyMap()

    /** Pictures from elsewhere, counted in: the picture tests' made-up ones. */
    internal var extraPictures: List<Shot> = emptyList()

    val zone: ZoneId get() = ZoneId.systemDefault()
    /** Weeks begin where the handheld's region has them begin, whatever language Tandem speaks. */
    val first: DayOfWeek get() = weekStart ?: WeekFields.of(java.util.Locale.getDefault()).firstDayOfWeek

    fun game(key: String): Game? = byKey[key]
    fun title(key: String): String = sessionTitle(key, byKey[key])
    fun sessions(): List<PlaySession> = HomeStore.sessions.filter { Privacy.canShowKey(it.k) }
    fun noteKey(s: PlaySession) = "${s.k}@${s.s}"

    /** The days, the games and the notes as they are now: a pass over the sessions, done where it is asked for. */
    fun gather() {
        val all = sessions()
        val notes = ExtrasStore.notes.sessions
        byKey = Libraries.games.associateBy { it.key }
        today = clock?.invoke() ?: LocalDate.now(zone)
        val made = JournalDays.byDay(all, zone)
        earliest = JournalDays.earliest(made, today)
        days = made
        games = JournalDays.games(all)
        noted = all.filter { !notes[noteKey(it)].isNullOrBlank() }.sortedByDescending { it.s }
        seconds = all.sumOf { it.d }
        total = PlayFacts.total().all
    }

    /** The pictures by the day they were taken: read from the folders, so off the main thread. */
    suspend fun loadPictures() {
        val found = (GalleryUi.shots ?: runCatching { withContext(Dispatchers.IO) { Gallery.scan() } }.getOrDefault(emptyList())) + extraPictures
        val made = found.filter { !it.video && (it.game == null || Privacy.canShow(it.game)) }.groupBy { JournalDays.dayOf(it.time, zone) }
        withContext(Dispatchers.Main) { pictures = made }
    }

    /** What was earned on [date], Tandem's own and the achievements that came with a day. */
    fun earned(date: LocalDate): List<Feat> = TrophyFeats.all.filter { it.earned && !it.finished && it.earnedAt > 0 && JournalDays.dayOf(it.earnedAt, zone) == date }
}

object JournalUi {
    enum class View { Days, Games, Notes }

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    val showing: Boolean get() = open && !away
    private var origin: Route? = null

    var view by mutableStateOf(View.Days)
        private set
    var day by mutableStateOf(LocalDate.now())
        private set
    /** Where the highlight is: the views, the calendar or the list, and under the calendar the day's sessions. */
    var row by mutableIntStateOf(ROW_MAIN)
        private set
    /** The row of the list in view (Games, Notes), and the session of the day the highlight is on. */
    var at by mutableIntStateOf(0)
        private set
    var pick by mutableIntStateOf(0)
        private set
    /** On one screen: the calendar or the list is up over the lower part. */
    var deck by mutableStateOf(false)
        private set

    const val ROW_VIEW = 0
    const val ROW_MAIN = 1
    const val ROW_DAY = 2

    internal var ctx: Context? = null
    private var wanted: Long = 0
    private var wantedGame: String? = null

    val today: JournalDay? get() = JournalData.days[day]
    private val size: Int get() = when (view) { View.Games -> JournalData.games.size; View.Notes -> JournalData.noted.size; View.Days -> 0 }

    /** The session the highlight is on: one of the day's, or the one a note belongs to. */
    val session: PlaySession?
        get() = when (view) {
            View.Days -> if (row == ROW_DAY) today?.sessions?.getOrNull(pick) else null
            View.Notes -> JournalData.noted.getOrNull(at)
            View.Games -> null
        }

    /** The game in view, by its key: the session's, or the list's. */
    val gameKey: String? get() = session?.k ?: if (view == View.Games) JournalData.games.getOrNull(at)?.key else null

    /** A moment to open on: its day, where a panel that showed a session leads. */
    fun want(ms: Long) {
        wanted = ms
        if (open) arrive()
    }

    /** A game to open on, in Games: where "its sessions" leads from anywhere. */
    fun showGame(key: String) {
        wantedGame = key
        if (open) arrive() else show()
    }

    private fun arrive() {
        wantedGame?.let { key ->
            wantedGame = null
            val i = JournalData.games.indexOfFirst { it.key == key }
            if (i >= 0) { view = View.Games; at = i; row = ROW_MAIN; wanted = 0; return }
        }
        val ms = wanted.takeIf { it > 0 } ?: return
        wanted = 0
        view = View.Days; row = ROW_MAIN
        day = JournalDays.dayOf(ms, JournalData.zone).let { if (it > JournalData.today) JournalData.today else if (it < JournalData.earliest) JournalData.earliest else it }
    }

    fun show() {
        if (open) { away = false; return }
        JournalData.gather()
        view = View.Days; row = ROW_MAIN; at = 0; pick = 0; deck = false
        day = JournalDays.opening(JournalData.days, JournalData.today)
        arrive()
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

    /** The sessions or the notes changed: the same day and the same place, as far as they are still there. */
    internal fun gathered() {
        if (!open) return
        at = at.coerceIn(0, (size - 1).coerceAtLeast(0))
        val n = today?.sessions?.size ?: 0
        if (row == ROW_DAY && n == 0) row = ROW_MAIN
        pick = pick.coerceIn(0, (n - 1).coerceAtLeast(0))
        if (day > JournalData.today) day = JournalData.today
    }

    private fun rtl() = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    fun goDay(to: LocalDate) {
        val d = if (to > JournalData.today) JournalData.today else if (to < JournalData.earliest) JournalData.earliest else to
        if (view != View.Days) return
        row = ROW_MAIN
        if (d == day) return
        day = d; pick = 0
        Sounds.move()
    }

    private fun stepDay(by: Int) {
        val to = JournalDays.step(day, by, JournalData.earliest, JournalData.today)
        if (to == day) return
        day = to; pick = 0
        Sounds.move()
    }

    fun goTo(i: Int) { if (i in 0 until size) { row = ROW_MAIN; if (i != at) { at = i; Sounds.move() } } }

    fun goSession(i: Int) {
        val n = today?.sessions?.size ?: 0
        if (i !in 0 until n) return
        if (row == ROW_DAY && pick == i) { act(); return }
        row = ROW_DAY; pick = i
        Sounds.move()
    }

    fun pickView(v: View) {
        if (v == view) return
        view = v; at = 0; pick = 0
        Sounds.select()
    }

    /** A: into the day from the calendar; on a session or a game, its note. */
    fun act() {
        when {
            view == View.Days && row == ROW_MAIN -> if ((today?.sessions?.size ?: 0) > 0) { row = ROW_DAY; pick = 0; deck = true; Sounds.select() } else Sounds.error()
            view == View.Games -> gameKey?.let { Sounds.select(); noteGame(it) } ?: Sounds.error()
            else -> session?.let { Sounds.select(); noteSession(it) } ?: Sounds.error()
        }
    }

    private fun noteSession(s: PlaySession) {
        val key = JournalData.noteKey(s)
        TextEntry.ask({ Tx.s(R.string.apps_journal_note_for, JournalData.title(s.k), formatPlayLong(s.d)) }, ExtrasStore.notes.sessions[key].orEmpty()) { t ->
            ExtrasStore.updateNotes { n -> n.copy(sessions = if (t.isBlank()) n.sessions - key else n.sessions + (key to t.trim().take(240))) }
        }
    }

    private fun noteGame(k: String) {
        TextEntry.ask({ Tx.s(R.string.apps_journal_note_about, JournalData.title(k)) }, ExtrasStore.notes.games[k].orEmpty()) { t ->
            ExtrasStore.updateNotes { n -> n.copy(games = if (t.isBlank()) n.games - k else n.games + (k to t.trim().take(400))) }
        }
    }

    /** Y: what else can be done with the session and the game in view, and with the whole history. */
    fun more() {
        Sounds.select()
        val s = session
        val k = gameKey
        val g = k?.let { JournalData.game(it) }
        val all = JournalData.sessions()
        val options = buildList {
            if (s != null) add("edit" to Tx.s(R.string.journal_more_edit))
            if (k != null) add("game" to Tx.s(R.string.apps_journal_game_note))
            if (g != null) add("rate" to Tx.s(R.string.apps_journal_rate))
            if (all.isNotEmpty()) add("export" to Tx.s(R.string.home_play_export))
            if (all.isNotEmpty()) add("clear" to Tx.s(R.string.stats_sessions_clear_all))
        }
        if (options.isEmpty()) { Toasts.show(Tx.s(R.string.apps_journal_empty)); return }
        val about = k?.let { JournalData.title(it) }
        ChoicePicker.open(
            choice(
                Tx.s(R.string.trophies_more), Glyph.Journal, Palette.Peach, Tx.s(R.string.journal_more_help), options, "",
                // Whose note and whose stars; the session is the one highlighted, and the files say where they went.
                details = buildMap { if (about != null) { put("game", about); if (g != null) put("rate", about) } },
                en = "More",
            ) { id ->
                when (id) {
                    "edit" -> s?.let { PlaySessions.openMenu(it) }
                    "game" -> k?.let { noteGame(it) }
                    "rate" -> g?.let { RatingUi.open(it) }
                    "export" -> (Host.activity ?: ctx)?.let { exportStats(it) }
                    "clear" -> Confirm.hold({ Tx.s(R.string.stats_sessions_clear_all_ask) }, { clearDetail(all, null) }, { Tx.s(R.string.common_clear) }) {
                        PlaySessions.clear(all)
                        Toasts.show(Tx.p(R.plurals.stats_sessions_cleared, all.size))
                    }
                }
            },
        )
    }

    /** The places along the strip: Play next, this one, Trophies, Stats. Going along it leaves this one, and Stats if it led here. */
    fun goPlace(i: Int) {
        when (i) {
            0 -> { Sounds.select(); close(); StatsUi.close(); PlayNextUi.show() }
            2 -> { close(); StatsUi.close(); TrophiesUi.show() }
            3 -> { close(); StatsUi.show() }
        }
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && !PlaySessions.open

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
        // On one screen the page steps through the days or the list; up or down brings the rest.
        if (ScreenRoles.alone && !deck) {
            if (dy != 0) { deck = true; Sounds.move() } else if (view == View.Days) stepDay(dx) else step(dx)
            return
        }
        when (row) {
            ROW_VIEW -> when {
                dx != 0 -> View.entries.getOrNull(view.ordinal + dx)?.let { pickView(it) }
                dy > 0 -> { row = ROW_MAIN; Sounds.move() }
            }
            ROW_DAY -> {
                val n = today?.sessions?.size ?: 0
                val to = pick + dx + dy * 2
                when {
                    to in 0 until n -> { pick = to; Sounds.move() }
                    dy < 0 -> { row = ROW_MAIN; Sounds.move() }
                    dy > 0 && pick < n - 1 -> { pick = n - 1; Sounds.move() }
                }
            }
            else -> if (view == View.Days) when {
                dx != 0 -> stepDay(dx)
                // Up from the month's first week are the views; the month before is a step left of the 1st.
                dy < 0 && day.dayOfMonth <= 7 -> { row = ROW_VIEW; Sounds.move() }
                else -> stepDay(dy * 7)
            } else when {
                dy < 0 && at == 0 -> { row = ROW_VIEW; Sounds.move() }
                else -> step(if (dy != 0) dy else dx)
            }
        }
    }

    private fun step(by: Int) {
        val to = at + by
        if (to !in 0 until size) return
        at = to
        Sounds.move()
    }

    fun back() {
        Sounds.back()
        when {
            row == ROW_DAY -> row = ROW_MAIN
            deck && ScreenRoles.alone -> { deck = false; row = ROW_MAIN }
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        when (b) {
            Button.R1 -> goPlace(2)
            Button.L1 -> goPlace(0)
            Button.Y -> more()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

/** "19:10 · 40 min". */
private fun sessionLine(s: PlaySession): String = Tx.s(R.string.apps_journal_day, Tx.time(Date(s.s)), formatPlayLong(s.d))

/** The Journal in words. Every number comes from data/JournalDays.kt. */
object JournalText {
    fun view(v: JournalUi.View): String = Tx.s(when (v) { JournalUi.View.Days -> R.string.journal_view_days; JournalUi.View.Games -> R.string.apps_journal_games; JournalUi.View.Notes -> R.string.journal_view_notes })

    /** What a day held: "1 h 10 min, 2 games.", and that it is the longest of the week when it is. */
    fun day(d: JournalDay?, date: LocalDate): String {
        if (d == null || d.sessions.isEmpty()) return Tx.s(R.string.journal_day_none)
        val said = Tx.p(R.plurals.journal_day_line, d.games.size, formatPlayLong(d.seconds), d.games.size)
        return if (JournalDays.longestThisWeek(date, JournalData.days, JournalData.today, JournalData.first)) said + " " + Tx.s(R.string.journal_day_longest) else said
    }

    /** "22 December", with its year when that is not this one. */
    fun date(date: LocalDate): String = Dates.main(date, if (date.year == JournalData.today.year) DateKind.WidgetDayMonth else DateKind.JournalDate)

    /** "December 2026", in the order the language writes it. */
    /**
     * The time beside the name. All of it when all of it is in sessions; when some has none (brought from another
     * frontend, or played before sessions were kept), both, each said for what it is: the Journal can only show sessions.
     */
    fun logged(sessions: Long, all: Long): String {
        val a = formatPlayLong(all)
        val s = formatPlayLong(sessions)
        // Two numbers only when there is more than the sessions hold, and it reads differently.
        return if (all <= sessions || a == s) Tx.s(R.string.apps_journal_logged, s) else Tx.s(R.string.journal_logged_of, s, a)
    }

    fun month(m: YearMonth): String = DateKind.JournalMonth.gregorian(m.atDay(1).atStartOfDay(JournalData.zone))

    fun weekday(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.FULL, Lang.locale)

    fun none(v: JournalUi.View): String = Tx.s(if (v == JournalUi.View.Notes) R.string.journal_none_notes else R.string.apps_journal_empty)
}

// ---------------------------------------------------------------------------------------------------- the page

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun JournalHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        JournalUi.ctx = ctx
        onDispose { if (JournalUi.ctx === ctx) JournalUi.ctx = null }
    }
    val open = JournalUi.open
    val showing = JournalUi.showing
    val sessions = HomeStore.sessions
    val notes = ExtrasStore.notes
    val libs = Libraries.all
    val view = Privacy.view
    LaunchedEffect(open, sessions, notes, libs, view) { if (open) { JournalData.gather(); JournalUi.gathered() } }
    LaunchedEffect(open, libs, view) { if (open) JournalData.loadPictures() }
    BackHandler(showing && !Nav.overlayOpen && !PlaySessions.open) { JournalUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> JournalUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { JournalUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize()) {
        JournalPageView()
    }
    // A session's own menu and its two editors, over the page.
    if (showing) PlaySessionPopups()
}

/** What stands along the bottom of the page, in the order it happened. */
private sealed interface Mark {
    class Session(val s: PlaySession, val caption: String) : Mark
    class Picture(val shot: Shot) : Mark
    class Trophy(val feat: Feat) : Mark
}

/** One page: a day, a game or a note. */
private class Leaf(val kicker: String, val title: String, val line: String, val note: String?, val game: Game?, val marks: List<Mark>, val more: Int)

private fun dayMarks(date: LocalDate, d: JournalDay?, room: Int): Pair<List<Mark>, Int> {
    val zone = JournalData.zone
    val marks = ArrayList<Pair<Long, Mark>>()
    d?.sessions?.forEach { marks += it.s to Mark.Session(it, sessionLine(it)) }
    JournalData.pictures[date]?.forEach { marks += it.time to Mark.Picture(it) }
    // A trophy with a day but no hour stands after the day's play.
    JournalData.earned(date).forEach { f -> marks += f.earnedAt.coerceAtLeast(date.atStartOfDay(zone).toInstant().toEpochMilli()) to Mark.Trophy(f) }
    return JournalDays.trail(marks, room)
}

private fun dayNote(d: JournalDay?): String? {
    val notes = ExtrasStore.notes.sessions
    return d?.sessions?.asReversed()?.firstNotNullOfOrNull { notes[JournalData.noteKey(it)]?.trim()?.ifEmpty { null } }
}

@Composable
private fun leaf(room: Int): Leaf? {
    val days = JournalData.days
    val notes = ExtrasStore.notes
    val pictures = JournalData.pictures
    val feats = TrophyFeats.all
    val lang = Lang.revision.intValue
    return when (JournalUi.view) {
        JournalUi.View.Days -> {
            val date = JournalUi.day
            val pick = if (JournalUi.row == JournalUi.ROW_DAY) JournalUi.pick else -1
            remember(date, days, notes, pictures, feats, lang, room, pick) {
                val d = days[date]
                val (marks, more) = dayMarks(date, d, room)
                // On one of the day's sessions the page is that session's: its game's picture and its own note.
                val on = d?.sessions?.getOrNull(pick)
                Leaf(
                    JournalText.date(date), JournalText.weekday(date), JournalText.day(d, date),
                    if (on != null) notes.sessions[JournalData.noteKey(on)]?.trim()?.ifEmpty { null } else dayNote(d),
                    (on?.k ?: d?.main)?.let { JournalData.game(it) }, marks, more,
                )
            }
        }
        JournalUi.View.Games -> {
            val g = JournalData.games.getOrNull(JournalUi.at) ?: return null
            remember(g.key, days, notes, lang, room) {
                val game = JournalData.game(g.key)
                val last = JournalData.sessions().filter { it.k == g.key }.sortedBy { it.s }.takeLast(room)
                Leaf(
                    Tx.p(R.plurals.apps_journal_game_sessions, g.sessions, g.sessions, game?.platform?.name ?: g.key.substringBefore('/')), JournalData.title(g.key),
                    Tx.s(R.string.journal_game_total, formatPlayLong(g.seconds)), notes.games[g.key]?.trim()?.ifEmpty { null }, game,
                    last.map { Mark.Session(it, Tx.s(R.string.apps_journal_day, Dates.main(it.s, DateKind.DayMonth), formatPlayLong(it.d))) }, 0,
                )
            }
        }
        JournalUi.View.Notes -> {
            val s = JournalData.noted.getOrNull(JournalUi.at) ?: return null
            remember(s, days, notes, pictures, feats, lang, room) {
                val date = JournalDays.dayOf(s.s, JournalData.zone)
                val (marks, more) = dayMarks(date, days[date], room)
                Leaf(JournalText.date(date), JournalData.title(s.k), sessionLine(s), notes.sessions[JournalData.noteKey(s)]?.trim(), JournalData.game(s.k), marks, more)
            }
        }
    }
}

@Composable
private fun JournalPageView() {
    val single = ScreenRoles.alone
    val ctx = LocalContext.current
    val page = leaf(if (single) 8 else 6)
    Box(Modifier.fillMaxSize().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("journal")) {
        val g = page?.game
        // The day's light is its game's: the main colour of its cover, or the Journal's own when there is none.
        val ink = tone(g?.let { CoverColors.of(ctx, it) })
        if (g != null) key(g.key) { HeroArt(g, Modifier.fillMaxSize(), video = false) }
        // With no picture the page has the sky of the other places; over one, only the shade its words stand on.
        Box(if (g == null) Modifier.fillMaxSize().trophyLight(ink, Palette.NightDeep, 120.dp, own = true, rtl = isRtl) else Modifier.fillMaxSize().dayShade(Palette.NightDeep, isRtl))

        Row(Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = 26.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).background(Palette.Peach, CircleShape), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Journal, Palette.NightDeep, Modifier.size(17.dp), cut = Palette.Peach) }
            Text(Tx.s(R.string.apps_journal_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Black)
            if (JournalData.total > 0) Text(JournalText.logged(JournalData.seconds, JournalData.total), color = Palette.Text.copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp).testTag("journal-logged"))
        }
        val covered = single && JournalUi.deck
        if (page == null) {
            if (!covered) Column(Modifier.align(Alignment.Center).padding(horizontal = 80.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Pip(84.dp, mood = 1)
                Text(JournalText.none(JournalUi.view), color = Palette.Text, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.testTag("journal-none"))
            }
        } else if (!covered) {
            Column(Modifier.align(Alignment.CenterStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 150.dp else 110.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(9.dp).background(Palette.Peach, CircleShape))
                    Text(page.kicker, color = Palette.Peach, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = Modifier.testTag("journal-kicker"))
                }
                val long = page.title.length
                LitTitle(page.title, ink, "journal-title", if (long > 24) 36.sp else if (long > 14) 46.sp else 60.sp)
                Text(
                    page.line, color = Palette.Text, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("journal-line"),
                    style = balanced().copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f)),
                )
                if (page.note != null) NotePill(page.note, Modifier.padding(top = 8.dp), 15.sp, 3)
            }
            Trail(page, Modifier.align(Alignment.BottomStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 58.dp else 24.dp))
        }
        if (single) {
            if (!JournalUi.deck) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { JournalHints() }
            AnimatedVisibility(JournalUi.deck, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(120))) {
                JournalDeck(Modifier.fillMaxWidth().fillMaxHeight(0.72f), compact = true)
            }
        }
    }
}

/**
 * The tone a page's title ends in: the cover's own hue, as bright as it goes and well coloured, so it reads on a
 * dark cover as on a pale one. A cover with no colour to speak of, or no cover, gives [none].
 */
internal fun tone(cover: Color?, none: Color = Palette.Peach): Color {
    if (cover == null) return none
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(cover.toArgb(), hsv)
    if (hsv[1] < 0.12f) return none
    hsv[1] = hsv[1].coerceIn(0.5f, 0.72f)
    hsv[2] = 1f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** A note as it is written: a bar of butter, then the words. */
@Composable
private fun NotePill(text: String, modifier: Modifier, size: androidx.compose.ui.unit.TextUnit, lines: Int, fill: Boolean = false) {
    Row(
        (if (fill) modifier.fillMaxWidth() else modifier).background(if (fill) Palette.Card else Palette.NightDeep.copy(alpha = 0.66f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 7.dp).testTag("journal-note"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(3.dp, size.value.dp * 1.15f).background(Palette.Butter, CircleShape))
        Text(text, color = Palette.Text, fontSize = size, lineHeight = size * 1.35f, fontWeight = FontWeight.Bold, fontStyle = if (isRtl || fill) FontStyle.Normal else FontStyle.Italic, maxLines = lines, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
    }
}

/** The shade over a day's picture: deep on the side the words begin, and along the bottom under the trail. */
internal fun Modifier.dayShade(deep: Color, rtl: Boolean): Modifier = drawWithCache {
    val dark = deep.copy(alpha = 0.8f)
    val side = Brush.horizontalGradient(if (rtl) listOf(Color.Transparent, dark.copy(alpha = 0.4f), dark) else listOf(dark, dark.copy(alpha = 0.4f), Color.Transparent), endX = size.width * 0.86f)
    val foot = Brush.verticalGradient(0.5f to Color.Transparent, 0.8f to deep.copy(alpha = 0.72f), 1f to deep.copy(alpha = 0.94f))
    val head = Brush.verticalGradient(0f to deep.copy(alpha = 0.6f), 0.24f to Color.Transparent)
    onDrawBehind { drawRect(side); drawRect(foot); drawRect(head) }
}

/**
 * A game as a small wide picture: its wide art, a screenshot or its cover, cropped to the place, with none of a
 * tile's marks on it. A game with no picture, or no longer in the library, is drawn as a session's cover is.
 */
@Composable
internal fun DayArt(key: String) {
    val g = JournalData.game(key)
    val meta = g?.meta
    val file = remember(key, meta) { g?.let { game -> Libraries.of(game)?.let { it.hero(game) ?: it.screenshot(game) ?: it.box(game) } } }
    if (file != null) AsyncImage(Images.fresh(file), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else SessionArt(key, g)
}

private val TrailHeight = 56.dp

/** The day along the bottom: what happened, in order, joined by a line. */
@Composable
private fun Trail(page: Leaf, modifier: Modifier) {
    if (page.marks.isEmpty()) return
    Row(modifier.testTag("journal-trail"), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        for ((i, m) in page.marks.withIndex()) {
            if (i > 0) Box(Modifier.height(TrailHeight), contentAlignment = Alignment.Center) { Box(Modifier.size(13.dp, 3.dp).background(Palette.Text.copy(alpha = 0.45f), CircleShape)) }
            when (m) {
                is Mark.Session -> TrailItem(104.dp, m.caption) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
                        DayArt(m.s.k)
                        // Which game it was, on its picture.
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
                        Text(
                            JournalData.title(m.s.k), Modifier.align(Alignment.BottomStart).padding(horizontal = 6.dp, vertical = 3.dp), color = Color.White, fontSize = 9.sp, lineHeight = 11.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(),
                        )
                    }
                }
                is Mark.Picture -> TrailItem(82.dp, Tx.s(R.string.journal_picture)) {
                    AsyncImage(m.shot.file, null, Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)).border(3.dp, Palette.Text, RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                }
                is Mark.Trophy -> TrailItem(82.dp, m.feat.title) { Medal(m.feat, 50.dp, 3.dp) }
            }
        }
        if (page.more > 0) Box(Modifier.height(TrailHeight), contentAlignment = Alignment.Center) {
            Text(Tx.s(R.string.journal_trail_more, page.more), color = Palette.Text.copy(alpha = 0.86f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun TrailItem(width: Dp, caption: String, content: @Composable () -> Unit) {
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(TrailHeight), contentAlignment = Alignment.Center) { content() }
        FitText(caption, MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold).forNames(), color = Palette.Text.copy(alpha = 0.92f), minScale = 0.72f)
    }
}

@Composable
internal fun RowScope.JournalHints() {
    val days = JournalUi.view == JournalUi.View.Days
    when {
        JournalUi.row == JournalUi.ROW_VIEW -> ButtonHint("◀▶", Tx.s(R.string.common_choose), Palette.Sky, tappable = false)
        days && JournalUi.row == JournalUi.ROW_MAIN -> {
            ButtonHint("◀▶", Tx.s(R.string.journal_hint_day), Palette.Sky, tappable = false)
            if ((JournalUi.today?.sessions?.size ?: 0) > 0) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint)
        }
        JournalUi.session != null || JournalUi.gameKey != null -> ButtonHint("A", Tx.s(R.string.apps_journal_note), Palette.Mint)
    }
    ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

// ---------------------------------------------------------------------------------------------------- the other screen

/** The other screen: the places, the three views, then the month with the day's sessions, or a list. */
@Composable
fun JournalDeck(modifier: Modifier = Modifier, compact: Boolean = false) {
    // A little of the day's light from the far top corner, as on the page.
    val ctx = LocalContext.current
    val ink = JournalUi.gameKey?.let { JournalData.game(it) }?.let { CoverColors.of(ctx, it) } ?: (if (JournalUi.view == JournalUi.View.Days) JournalUi.today?.main?.let { JournalData.game(it) }?.let { CoverColors.of(ctx, it) } else null)
    val rtl = isRtl
    Column(
        modifier.background(Palette.NightDeep).drawBehind {
            if (ink != null) drawRect(Brush.radialGradient(listOf(lerp(Palette.NightDeep, ink, 0.34f), Palette.NightDeep.copy(alpha = 0f)), center = Offset(if (rtl) size.width * 0.12f else size.width * 0.88f, 0f), radius = size.width * 0.85f))
        }.pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp).testTag("journal-deck"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
    ) {
        if (!compact) PlacesStrip(1) { JournalUi.goPlace(it) }
        val shape = RoundedCornerShape(17.dp)
        Row(
            Modifier.fillMaxWidth().height(if (compact) 34.dp else 40.dp).clip(shape).background(Palette.Card).border(2.dp, if (JournalUi.row == JournalUi.ROW_VIEW) Palette.Text else Color.Transparent, shape).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (v in JournalUi.View.entries) {
                val on = JournalUi.view == v
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(13.dp)).background(if (on) Palette.Peach else Color.Transparent).clickable { JournalUi.pickView(v) }.testTag("journal-view-${v.name}"),
                    contentAlignment = Alignment.Center,
                ) { FitText(JournalText.view(v), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (on) Palette.NightDeep else Palette.Text, minScale = 0.7f) }
            }
        }
        when (JournalUi.view) {
            // On one screen the month and its day stand side by side: the room is wide and low.
            JournalUi.View.Days -> if (compact) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) { Month(true) }
                DayLines(Modifier.weight(1f).fillMaxHeight(), 4)
            } else { Month(false); DayLines(Modifier.fillMaxWidth().weight(1f), 2) }
            JournalUi.View.Games -> Rows(JournalData.games.size, compact, Modifier.fillMaxWidth().weight(1f)) { i, focused, here, m ->
                val g = JournalData.games[i]
                val game = JournalData.game(g.key)
                DeckRow(
                    g.key, JournalData.title(g.key), ExtrasStore.notes.games[g.key]?.trim()?.ifEmpty { null } ?: Tx.p(R.plurals.apps_journal_game_sessions, g.sessions, g.sessions, game?.platform?.name ?: g.key.substringBefore('/')),
                    formatPlayLong(g.seconds), focused, here, m,
                ) { JournalUi.goTo(i) }
            }
            JournalUi.View.Notes -> Rows(JournalData.noted.size, compact, Modifier.fillMaxWidth().weight(1f)) { i, focused, here, m ->
                val s = JournalData.noted[i]
                DeckRow(s.k, JournalData.title(s.k), ExtrasStore.notes.sessions[JournalData.noteKey(s)].orEmpty().trim(), Dates.main(s.s, DateKind.Added), focused, here, m) { JournalUi.goTo(i) }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { JournalHints() } }
    }
}

/** The month the day in view is in: its name, the weekdays, and a cell a day; a played day wears its game. */
@Composable
private fun ColumnScope.Month(compact: Boolean) {
    val day = JournalUi.day
    val month = YearMonth.from(day)
    val first = JournalData.first
    val cells = remember(month, first) { JournalDays.month(month, first) }
    val days = JournalData.days
    val today = JournalData.today
    Text(
        JournalText.month(month), color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.padding(start = 4.dp).testTag("journal-month"),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 7) Text(
            first.plus(i.toLong()).getDisplayName(TextStyle.NARROW, Lang.locale), Modifier.weight(1f), color = Palette.Muted, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
    val weeks = cells.chunked(7)
    val tall = if (weeks.size > 5) 23.dp else 28.dp
    Column(if (compact) Modifier.weight(1f) else Modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (week in weeks) Row(Modifier.fillMaxWidth().then(if (compact) Modifier.weight(1f) else Modifier.height(tall)), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 7) {
                val date = week.getOrNull(i)
                if (date == null) { Spacer(Modifier.weight(1f)); continue }
                val played = days[date]
                val later = date > today
                val on = date == day
                val cell = RoundedCornerShape(8.dp)
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(cell)
                        .then(if (played == null && !later) Modifier.border(1.5.dp, Palette.Card, cell) else Modifier)
                        .clickable(enabled = !later) { JournalUi.goDay(date) }.testTag(if (on) "journal-day-on" else "journal-day"),
                ) {
                    if (played != null) {
                        val k = played.main
                        if (k != null) DayArt(k)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                    }
                    Text(
                        date.dayOfMonth.toString(), color = if (played != null) Color.White else Palette.Muted, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(start = 6.dp, top = 3.dp).alpha(if (later) 0.4f else 1f),
                        style = LocalTextStyle.current.copy(shadow = if (played != null) Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1f), 4f) else null),
                    )
                    if (on) Box(Modifier.fillMaxSize().border(2.dp, Palette.Text.copy(alpha = if (JournalUi.row == JournalUi.ROW_MAIN) 1f else 0.55f), cell))
                }
            }
        }
    }
}

/** By the month: the day's sessions two to a line, then its note; [room] lines, moving with the highlight. */
@Composable
private fun DayLines(modifier: Modifier, room: Int) {
    val d = JournalUi.today
    val sessions = d?.sessions.orEmpty()
    val notes = ExtrasStore.notes.sessions
    if (sessions.isEmpty()) {
        // With nothing played at all, what the Journal is for; else only that this day was a quiet one.
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                Tx.s(if (JournalData.days.isEmpty()) R.string.apps_journal_empty else R.string.journal_day_none), color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.padding(horizontal = 30.dp).testTag("journal-day-none"),
            )
        }
        return
    }
    val inDay = JournalUi.row == JournalUi.ROW_DAY
    val on = if (inDay) sessions.getOrNull(JournalUi.pick) else null
    val note = if (on != null) notes[JournalData.noteKey(on)]?.trim()?.ifEmpty { null } else dayNote(d)
    val pairs = sessions.indices.chunked(2)
    val lines = pairs.size + if (note != null) 1 else 0
    val start = (JournalUi.pick / 2).coerceAtMost(lines - room).coerceAtLeast(0).let { if (inDay) it else 0 }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (line in start until minOf(lines, start + room)) {
            if (line < pairs.size) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in pairs[line]) {
                    val s = sessions[i]
                    val focused = inDay && JournalUi.pick == i
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (focused) Palette.CardHigh else Palette.Card).border(2.dp, if (focused) Palette.Text else Color.Transparent, shape)
                            .clickable { JournalUi.goSession(i) }.padding(horizontal = 6.dp, vertical = 3.dp).testTag("journal-session"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(46.dp, 28.dp).clip(RoundedCornerShape(7.dp))) { DayArt(s.k) }
                        Column(Modifier.weight(1f)) {
                            Text(JournalData.title(s.k), color = Palette.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
                            Text(sessionLine(s), color = Palette.Muted, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        // A session with a note of its own says so.
                        if (!notes[JournalData.noteKey(s)].isNullOrBlank()) Box(Modifier.size(3.dp, 16.dp).background(Palette.Butter, CircleShape))
                    }
                }
                if (pairs[line].size == 1) Spacer(Modifier.weight(1f))
            } else if (note != null) NotePill(note, Modifier.weight(1f), 13.sp, 1, fill = true)
        }
        repeat((room - (minOf(lines, start + room) - start)).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}

/** A list of [n] rows, as many as fit, moving with the one in view. */
@Composable
private fun Rows(n: Int, compact: Boolean, modifier: Modifier, row: @Composable (Int, Boolean, Boolean, Modifier) -> Unit) {
    val at = JournalUi.at
    val room = if (compact) 4 else 6
    val start = (at - 2).coerceAtMost(n - room).coerceAtLeast(0)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
        if (n == 0) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(JournalText.none(JournalUi.view), color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 30.dp))
        }
        for (i in start until minOf(n, start + room)) row(i, i == at && JournalUi.row == JournalUi.ROW_MAIN, i == at, Modifier.weight(1f))
        if (n > 0) repeat((room - (minOf(n, start + room) - start)).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun DeckRow(key: String, title: String, line: String, right: String, focused: Boolean, here: Boolean, modifier: Modifier, tap: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (here) Palette.CardHigh else Palette.Card).border(2.dp, if (focused) Palette.Text else Color.Transparent, shape).clickable { tap() }
            .padding(horizontal = 8.dp, vertical = 3.dp).testTag("journal-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(8.dp))) { DayArt(key) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Text(line, color = Palette.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        }
        Text(right, color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
