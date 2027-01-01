package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.JournalNote
import io.github.zahakj.tandem.data.GameMarks
import io.github.zahakj.tandem.data.OwnMark
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlayLand
import io.github.zahakj.tandem.data.PlayMark
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayStory
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.FeatGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Date

/*
 * One game's play on a page of its own. This file is what it shows, its state and its buttons; it is drawn in
 * PlayPage.kt, and data/PlayStory.kt makes the figures and the land. Nothing here is kept: it is all read from the
 * sittings, the achievements, the notes and the pictures there are.
 */

/** Everything the page says of [game], gathered once and again when what it comes from changes. */
internal class PlayPageData(
    val game: Game, val story: PlayStory, val land: PlayLand, val today: LocalDate,
    val shelf: FeatGame?, val note: JournalNote?, val pictures: List<Shot>, val marks: List<PlayMark>, val lastAt: Long,
    val way: GameWay? = null, val seen: io.github.zahakj.tandem.RaSeen.Line? = null,
) {
    /** The way ahead is drawn where there is land of some days to go on from. */
    val far: GameWay? get() = way?.takeIf { it.part != null && story.days.size > 1 }

    /** The closest achievement that may be named here: a step of the story still to come is not, for its name tells the story. */
    val next: io.github.zahakj.tandem.data.Feat? = shelf?.nextOutsideStory

    /** The picture of one of [marks], by its id. */
    fun picture(id: String): Shot? = pictures.firstOrNull { it.file.path == id }

    /** Played once at most, and no picture of it: a single screen needs no second half. */
    val little: Boolean get() = story.days.size <= 1 && story.times <= 1 && pictures.isEmpty()

    companion object {
        /** The most pictures in the strip. */
        private const val MOST = 12

        fun today(): LocalDate = JournalData.clock?.invoke() ?: LocalDate.now(JournalData.zone)

        fun story(game: Game, meta: GameMeta, sessions: List<PlaySession>): PlayStory =
            PlayStory.of(sessions.filter { it.k == game.key }, meta.playSeconds, meta.playCount, today(), JournalData.zone)

        fun of(game: Game, shots: List<Shot>, seen: io.github.zahakj.tandem.RaSeen.Line? = null, placed: Float? = null): PlayPageData {
            val zone = JournalData.zone
            val sessions = HomeStore.sessions.filter { it.k == game.key }
            val meta = game.meta
            val story = story(game, meta, sessions)
            val shelf = GameFeats.whole.games.firstOrNull { it.game == game.key }
            val kept = ExtrasStore.notes
            val note = JournalDays.notes(kept.sessions.filterKeys { it.substringBeforeLast('@') == game.key }, sessions, zone).values.flatten().maxByOrNull { it.at }
                ?: kept.games[game.key]?.takeIf { it.isNotBlank() }?.let { JournalNote("", game.key, 0, it.trim(), null) }
            val own = shots.filter { !it.video && it.game?.key == game.key }.sortedByDescending { it.time }
            val first = story.first
            fun mark(id: String, picture: Boolean, at: Long): PlayMark? {
                val day = ChronoUnit.DAYS.between(first ?: return null, JournalDays.dayOf(at, zone))
                return if (day < 0 || day > story.span) null else PlayMark(id, picture, day.toFloat())
            }
            val marks = shelf?.feats.orEmpty().filter { it.earned && it.earnedAt > 0 }.mapNotNull { mark(it.key, false, it.earnedAt) } +
                own.take(40).mapNotNull { mark(it.file.path, true, it.time) }
            val way = GameWay.of(game.key, meta)?.let { w -> if (placed == null) w else GameWay(w.lead, w.quiet, placed, GameWay.End.None) }
            return PlayPageData(game, story, PlayLand(story), today(), shelf, note, own.take(MOST), marks, maxOf(meta.lastPlayed, sessions.maxOfOrNull { it.s } ?: 0), way, seen)
        }
    }
}

object PlayPageUi {
    /** What the highlight goes through. [Top] only where nothing else is on the first half of a single screen. */
    enum class Row { Top, Achievements, Note, Pictures }

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The Journal or the achievements opened from here stand over it; B there comes back. */
    val showing: Boolean get() = open && !away && !AchievementsUi.open && !JournalUi.open
    private var origin: Route? = null
    private var key: String? = null

    internal var data by mutableStateOf<PlayPageData?>(null)
        private set
    /** Counts the openings: the land rises once for each. */
    internal var opened by mutableIntStateOf(0)
        private set
    private var chosen by mutableStateOf(Row.Achievements)
    var picture by mutableIntStateOf(0)
        private set
    private var shots: List<Shot> = emptyList()
    internal val hosts = PageHosts()
    private val ctx: Context? get() = hosts.ctx
    internal var seen: io.github.zahakj.tandem.RaSeen.Line? = null

    /** Left and Right move the player's mark along the way: where it is meanwhile. */
    internal var placing by mutableStateOf<Float?>(null)
        private set

    internal val rows: List<Row>
        get() {
            val d = data ?: return emptyList()
            return listOfNotNull(if (d.shelf != null) Row.Achievements else if (ScreenRoles.alone && !d.little) Row.Top else null, Row.Note, Row.Pictures.takeIf { d.pictures.isNotEmpty() })
        }
    val row: Row get() = rows.let { r -> if (chosen in r) chosen else r.firstOrNull() ?: Row.Note }

    /** The second half of a single screen, one press down: the weeks, the note and the pictures. */
    internal val below: Boolean get() = (row == Row.Note || row == Row.Pictures) && data?.little != true

    fun show(game: Game) {
        if (!Privacy.canShow(game)) { Sounds.error(); return }
        key = game.key
        shots = GalleryUi.shots.orEmpty() + JournalData.extraPictures
        seen = null; placing = null
        data = PlayPageData.of(game, shots)
        chosen = if (ScreenRoles.alone && data?.shelf == null) Row.Top else Row.Achievements
        picture = 0
        origin = Nav.route
        away = false; open = true; opened++
        Sounds.page()
    }

    fun close() {
        if (!open) return
        ToolMenu.drop(MENU)
        placing = null
        open = false; away = false; origin = null
    }

    internal fun routeIs(route: Route) { if (open && away && route == origin) away = false }

    /** What it is made from changed. A game hidden or gone meanwhile takes its page along. */
    internal fun gather() {
        if (!open) return
        val game = Libraries.games.firstOrNull { it.key == key }
        if (game == null || !Privacy.canShow(game)) { close(); return }
        data = PlayPageData.of(game, shots, seen, placing)
        picture = picture.coerceIn(0, ((data?.pictures?.size ?: 0) - 1).coerceAtLeast(0))
    }

    internal suspend fun loadPictures() {
        shots = (GalleryUi.shots ?: runCatching { withContext(Dispatchers.IO) { Gallery.scan() } }.getOrDefault(emptyList())) + JournalData.extraPictures
        gather()
    }

    /**
     * RetroAchievements' line about this game: the one kept, and then the one it has now, asked for at most every few
     * minutes and only for a game it knows.
     */
    internal suspend fun loadSeen() {
        val game = data?.game ?: return
        val ra = io.github.zahakj.tandem.RetroAchievements
        suspend fun take() { val line = ra.lastSeen(game); if (line != null && line != seen && data?.game?.key == game.key) { seen = line; gather() } }
        take()
        if (!ra.enabled || (ra.knownMatch(game) ?: 0) <= 0 || Privacy.isHidden(game)) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (askedAt != 0L && now - askedAt < 5 * 60_000L) return
        askedAt = now
        runCatching { ra.profile() }
        take()
    }
    private var askedAt = 0L

    /** The player's own mark: the next one first, then their own words, its place, and none. */
    private fun markRow(d: PlayPageData): MenuAction {
        val key = d.game.key
        val now = GameMarks.now(key)
        val (sets, none) = GameMarks.choices(key).partition { it.mark != null }
        fun choice(c: GameMarks.Choice, glyph: Glyph) = MenuChoice(c.label, false, glyph = glyph) { GameMarks.choose(key, c) }
        return MenuAction(
            "mark", Tx.s(R.string.howfar_row), Glyph.Pin, Palette.Mint, value = now,
            choices = sets.map { choice(it, Glyph.Forward) } +
                MenuChoice(Tx.s(R.string.howfar_mark_write), false, glyph = Glyph.Pencil) { writeMark(d) } +
                listOfNotNull(MenuChoice(Tx.s(R.string.howfar_mark_place), false, glyph = Glyph.Move) { place() }.takeIf { now != null && d.story.days.size > 1 && canPlace(d) }) +
                none.map { choice(it, Glyph.Close) },
        ) {}
    }

    /** A story's own steps, and the end, say better where the player is than a point put there by hand. */
    private fun canPlace(d: PlayPageData) = d.way?.end == GameWay.End.None

    private fun writeMark(d: PlayPageData) {
        val key = d.game.key
        val had = OwnStore.data.marks[key]
        TextEntry.ask({ Tx.s(R.string.howfar_mark_about, sessionTitle(key, d.game)) }, had?.words.orEmpty()) { t ->
            OwnStore.mark(key, if (t.isBlank()) null else OwnMark(t, had?.way, System.currentTimeMillis()))
        }
    }

    private fun place() { placing = (data?.way?.part ?: 0.5f).let { kotlin.math.round(it * 20) / 20f }.coerceIn(0.05f, OwnMark.MOST); gather() }

    internal fun placeBy(d: Int) {
        val to = ((placing ?: return) + d * 0.05f).coerceIn(0.05f, OwnMark.MOST)
        if (to != placing) { placing = to; Sounds.move(); gather() }
    }

    internal fun placed(keep: Boolean) {
        val at = placing ?: return
        val key = this.key ?: return
        placing = null
        if (keep) { Sounds.select(); OwnStore.data.marks[key]?.let { OwnStore.mark(key, it.copy(way = at)) } } else Sounds.back()
        gather()
    }

    /** A row touched: the highlight goes there and it opens. */
    fun tap(to: Row, at: Int = 0) {
        if (placing != null) return
        chosen = to
        if (to == Row.Pictures) picture = at
        act()
    }

    fun act() {
        if (placing != null) { placed(keep = true); return }
        val d = data ?: return
        when (row) {
            Row.Top -> Unit
            Row.Achievements -> { val s = d.shelf ?: return; Sounds.select(); AchievementsUi.showGame(d.game); AchievementsUi.want(s.landing?.key) }
            Row.Note -> { Sounds.select(); writeNote(d) }
            Row.Pictures -> {
                val s = d.pictures.getOrNull(picture) ?: return
                away = true
                openTool(ctx ?: return, GalleryUi.ID) { GalleryUi.landOn = s.file.path; FocusMemory.remember(Route.Tool(GalleryUi.ID).key, s.file.path) }
            }
        }
    }

    /** The note in view is changed where it is kept: with its sitting, or with the game, where a first one goes. */
    private fun writeNote(d: PlayPageData) {
        val key = d.note?.key.orEmpty()
        val game = d.game.key
        TextEntry.ask({ Tx.s(R.string.apps_journal_note_about, sessionTitle(game, d.game)) }, d.note?.text.orEmpty()) { t ->
            ExtrasStore.updateNotes { n ->
                if (key.isEmpty()) n.copy(games = if (t.isBlank()) n.games - game else n.games + (game to t.trim().take(400)))
                else n.copy(sessions = if (t.isBlank()) n.sessions - key else n.sessions + (key to t.trim().take(240)))
            }
        }
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "playpage"

    fun menu() {
        val d = data ?: return
        ToolMenu.open(MENU, buildList {
            add(markRow(d))
            add(MenuAction("note", Tx.s(R.string.apps_journal_note), Glyph.Pencil, Palette.Butter) { writeNote(d) })
            if (d.story.days.isNotEmpty()) add(MenuAction("edit", Tx.s(R.string.playstory_edit), Glyph.Clock, Palette.Sky) { JournalUi.showGame(d.game.key) })
            add(MenuAction("rate", Tx.s(R.string.apps_journal_rate), Glyph.Star, Palette.Butter) { RatingUi.open(d.game) })
        })
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && !PlaySessions.open

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        if (ToolMenu.onKey(code, down, repeat)) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (placing != null) {
            if (dx != 0 && down) placeBy(if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -dx else dx)
            if (dx != 0 || dy != 0) return true
        }
        if (dx != 0 || dy != 0) { if (down) pad(if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -dx else dx, dy); return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; act() }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        val r = rows
        if (dy != 0) r.getOrNull(r.indexOf(row) + dy)?.let { chosen = it; Sounds.move() }
        else if (row == Row.Pictures) (picture + dx).takeIf { it in data?.pictures.orEmpty().indices }?.let { picture = it; Sounds.move() }
    }

    fun back() { if (placing != null) placed(keep = false) else { Sounds.back(); close() } }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        when (b) {
            Button.Y -> if (placing == null) menu()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

/** The page in words. */
internal object PlayPageText {
    /** Past a hundred hours the minutes say nothing more. */
    fun time(seconds: Long): String = if (seconds >= 100 * 3600L) formatPlayLong(seconds / 3600 * 3600) else formatPlayLong(seconds)

    fun date(d: LocalDate, today: LocalDate): String = Dates.main(d, if (d.year == today.year) DateKind.WidgetDayMonth else DateKind.Date)

    /** "36 times since 4 October", "Played once, on 3 December", "Played 12 times"; null where not even that is known. */
    fun under(s: PlayStory, today: LocalDate): String? {
        val since = s.since
        return when {
            s.seconds <= 0 && s.times == 0 -> null
            s.once && since != null -> Tx.s(R.string.playstory_once, date(since, today))
            s.times <= 0 -> null
            since != null -> Tx.p(R.plurals.playstory_since, s.times, s.times, date(since, today))
            else -> Tx.p(R.plurals.playstory_times, s.times)
        }
    }

    /** "Today", "Yesterday", "24 days ago" up to a month, then the date. */
    fun ago(d: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(d, today).toInt()) {
        in Int.MIN_VALUE..0 -> Tx.s(R.string.playstory_today)
        1 -> Tx.s(R.string.common_yesterday).replaceFirstChar { it.titlecase(Lang.locale) }
        in 2..30 -> Tx.p(R.plurals.common_days_ago, n)
        else -> date(d, today)
    }

    /** "Wednesday, 3 December, 20:00". */
    fun moment(ms: Long, today: LocalDate): String {
        val d = JournalDays.dayOf(ms, JournalData.zone)
        return Tx.s(R.string.story_pair, Dates.main(d, if (d.year == today.year) DateKind.LongDay else DateKind.JournalDay), Tx.time(Date(ms)))
    }

    /** The figures there are, each with its few words. */
    fun facts(d: PlayPageData): List<Pair<String, String>> = buildList {
        val s = d.story
        if (s.average > 0 && s.times > 1) add(formatPlayLong(s.average) to Tx.s(R.string.playstory_average))
        if (s.longest > 0 && s.times > 1) add(formatPlayLong(s.longest) to Tx.s(R.string.playstory_longest))
        if (s.bestRun > 1) add(Tx.p(R.plurals.playstory_days, s.bestRun) to Tx.s(R.string.playstory_row))
        if (d.lastAt > 0) add(ago(JournalDays.dayOf(d.lastAt, JournalData.zone), d.today) to Tx.s(R.string.playstory_last))
    }

    fun next(f: Feat): String = FeatText.title(f)
}

/** Once in the app root, over the home and under the other places: what its rows open stands over it. */
@Composable
fun PlayPageHost() {
    PlayPageUi.hosts.Here()
    val open = PlayPageUi.open
    val showing = PlayPageUi.showing
    LaunchedEffect(Unit) { GamePace.follow() }
    // Only an open page follows what it shows: closed, a change to any game must not wake it on every home.
    if (open) {
        val libs = Libraries.all
        val view = Privacy.view
        LaunchedEffect(HomeStore.sessions, ExtrasStore.notes, libs, view, Store.meta, GameFeats.whole, GameFeats.stories, OwnStore.data.marks, GamePace.now, Lang.revision.intValue) { PlayPageUi.gather() }
        LaunchedEffect(libs, view) { PlayPageUi.loadPictures() }
    }
    LaunchedEffect(PlayPageUi.opened) { if (PlayPageUi.open) PlayPageUi.loadSeen() }
    // Nothing but this page is over the home here: a menu's own Back comes first.
    // Made as the page comes up: a home drawn anew since the start would else have B before it.
    if (showing) BackHandler(!Nav.overlayOpen && !PlaySessions.open) { PlayPageUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> PlayPageUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { PlayPageUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize(), still = true, start = true) { PlayPage() }
}
