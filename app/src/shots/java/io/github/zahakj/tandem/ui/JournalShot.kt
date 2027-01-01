package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayTotals
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.TimeToBeat
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Journal in the whole of Tandem, both screens side by side or one alone, over the made-up library with a made-up
 * year of play: journal/<what>-<language>.png. On the way it checks what the pages say, what the buttons do and where A leads.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class JournalShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "journal").apply { mkdirs() } }
    private lateinit var tag: String
    /** 1: half the Thor's pixels, as every picture test has it. 2: the Thor's own, for the guide. */
    private var scale = 1
    /** One screen's pixels and density, when not the two of the Thor. */
    private var panel: Triple<Int, Int, Float>? = null
    private var words = 1f

    private fun game(title: String): Game = Libraries.games.first { it.title == title }
    private val today = LocalDate.of(2026, 12, 24)
    private fun day(n: Int) = LocalDate.of(2026, 12, n)
    private fun at(day: Int, hour: Int, minute: Int) = at(12, day, hour, minute)
    private fun at(month: Int, day: Int, hour: Int, minute: Int) = LocalDate.of(2026, month, day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun at(date: LocalDate) = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    /** A picture's fade starts when it is first drawn and goes by the device's clock: past it, or the tiles look empty. */
    private fun pastFades() = repeat(2) { SettingsClarityShot.picture(rule.activity).recycle(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); settle(200) }

    private fun save(name: String, still: Boolean = true) {
        if (still) pastFades()
        val whole = SettingsClarityShot.picture(rule.activity)
        val b = panel?.let { Bitmap.createBitmap(whole, 0, 0, it.first, it.second) } ?: whole
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        whole.recycle()
    }

    /** A picture somebody took while playing, drawn here: a made-up sky in a file. */
    private fun picture(name: String, sky: Int, ground: Int): File {
        val b = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawColor(sky)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFFFF3D6.toInt(); c.drawCircle(230f, 70f, 26f, p)
        p.color = ground
        c.drawPath(android.graphics.Path().apply { moveTo(0f, 200f); lineTo(70f, 110f); lineTo(130f, 160f); lineTo(200f, 96f); lineTo(320f, 200f); close() }, p)
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "journal-$name.png")
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return file
    }

    /** A December: sixteen days played, two of them told in full, with a note, three pictures and two things earned. */
    private fun december() {
        val one = mapOf(
            1 to "Meadow Makers", 2 to "Meadow Makers", 4 to "Lantern Bay", 5 to "Lantern Bay", 6 to "Lantern Bay", 8 to "Tiny Tactics", 11 to "Coral Quest", 12 to "Coral Quest",
            13 to "Coral Quest", 15 to "Star Kite Racing", 16 to "Coral Quest", 18 to "Drift Island", 20 to "Tiny Tactics", 21 to "Star Kite Racing",
        )
        val sessions = one.map { (d, t) -> PlaySession(game(t).key, at(d, 20, 0), 45 * 60L) } + listOf(
            PlaySession(game("Coral Quest").key, at(19, 10, 5), 70 * 60L), PlaySession(game("Tiny Tactics").key, at(19, 15, 40), 35 * 60L), PlaySession(game("Drift Island").key, at(19, 22, 15), 20 * 60L),
            PlaySession(game("Comet Courier").key, at(22, 19, 10), 40 * 60L), PlaySession(game("Star Kite Racing").key, at(22, 21, 30), 30 * 60L),
        )
        // November and October too, so another month has something in it.
        val before = listOf(3 to "Coral Quest", 7 to "Echo Shrine", 8 to "Echo Shrine", 14 to "Paper Lantern", 21 to "Meadow Makers", 22 to "Lantern Bay", 28 to "Drift Island", 29 to "Comet Courier")
        val older = before.flatMap { (d, t) -> listOf(11, 10).map { m -> PlaySession(game(t).key, LocalDate.of(2026, m, d).atTime(19, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), 50 * 60L) } }
        HomeStore.editSessions { older + sessions }
        val comet = sessions.first { it.k == game("Comet Courier").key }
        ExtrasStore.updateNotes { it.copy(sessions = mapOf("${comet.k}@${comet.s}" to "Found the east lighthouse at last.", "snes/Old Cartridge.sfc@${at(9, 20, 0)}" to "Lent it to a friend."), games = mapOf(game("Coral Quest").key to "The reef is the best part.")) }
        JournalData.extraPictures = listOf(
            Shot(picture("comet", 0xFF5A2E66.toInt(), 0xFF2A1638.toInt()), at(22, 19, 30), "test", game("Comet Courier")),
            Shot(picture("coral-1", 0xFF1F6E78.toInt(), 0xFF0E3440.toInt()), at(19, 10, 40), "test", game("Coral Quest")),
            Shot(picture("coral-2", 0xFF2A8088.toInt(), 0xFF123C48.toInt()), at(19, 11, 0), "test", game("Coral Quest")),
        )
        val c = game("Comet Courier")
        val t = game("Tiny Tactics")
        GameFeats.extra =
            Feats.ofGame(FeatFrom.Retro, c.key, c.title, 1000, listOf(FeatItem("1", "Lamplighter", "Light every lamp on the pier.", true, at(22, 19, 45), 300), FeatItem("2", "Night shift", "Deliver after dark.", false, holders = 200))) +
            Feats.ofGame(FeatFrom.Retro, t.key, t.title, 500, listOf(FeatItem("1", "First win", "Win a battle.", true, at(19, 16, 10), 450), FeatItem("2", "Checkmate", "Win the last battle.", false, holders = 5)))
    }

    /**
     * A year. This week (Monday the 21st to today, Thursday): 6 h 20 min in four games, 3 h of it in one, which is
     * ahead but not most. December: seven games, one more than the picture names. The year: one game with a little
     * over half of it.
     */
    private fun year() {
        fun s(title: String, month: Int, day: Int, hour: Int, minute: Int, minutes: Int) = PlaySession(game(title).key, at(month, day, hour, minute), minutes * 60L)
        val week = listOf(
            s("Coral Quest", 12, 21, 19, 0, 70), s("Tiny Tactics", 12, 21, 21, 0, 30),
            s("Coral Quest", 12, 22, 18, 30, 40), s("Comet Courier", 12, 22, 20, 0, 40), s("Star Kite Racing", 12, 22, 21, 30, 25),
            s("Coral Quest", 12, 23, 19, 0, 35), s("Tiny Tactics", 12, 23, 20, 30, 30), s("Comet Courier", 12, 23, 21, 30, 30),
            s("Coral Quest", 12, 24, 18, 0, 35), s("Tiny Tactics", 12, 24, 19, 0, 25), s("Star Kite Racing", 12, 24, 20, 0, 20),
        )
        val month = listOf(1, 2, 3, 5, 6).map { s("Meadow Makers", 12, it, 20, 0, 60) } + listOf(8, 9, 10).map { s("Lantern Bay", 12, it, 20, 0, 90) } +
            listOf(12, 13).map { s("Drift Island", 12, it, 15, 0, 60) } + s("Coral Quest", 12, 15, 20, 0, 60)
        val last = listOf(s("Coral Quest", 12, 15, 21, 30, 40), s("Drift Island", 12, 19, 14, 0, 70), s("Tiny Tactics", 12, 20, 16, 0, 80))
        val year = (3..8).map { s("Meadow Makers", 8, it, 20, 0, 120) } + s("Lantern Bay", 3, 14, 14, 0, 150)
        HomeStore.editSessions { week + month + last + year }
        fun set(title: String, change: (GameMeta) -> GameMeta) = Store.update(game(title).key, change)
        set("Coral Quest") { it.copy(status = "playing", statusAt = at(12, 21, 19, 0)) }
        set("Tiny Tactics") { it.copy(status = "playing", statusAt = at(12, 20, 19, 0)) }
        set("Night Bloom") { it.copy(status = "backlog", statusAt = at(11, 2, 10, 0), timeToBeat = TimeToBeat(main = 12 * 3600)) }
        set("Echo Shrine") { it.copy(status = "backlog", statusAt = at(10, 5, 10, 0)) }
        set("Lantern Bay") { it.copy(status = "finished", statusAt = at(12, 10, 22, 0), finishedAt = at(12, 10, 22, 0)) }
        set("Meadow Makers") { it.copy(status = "completed", statusAt = at(8, 8, 22, 0), finishedAt = at(8, 8, 22, 0)) }
        set("Paper Lantern") { it.copy(status = "finished", statusAt = at(1, 2, 10, 0) - 40L * 86_400_000, finishedAt = at(1, 2, 10, 0) - 40L * 86_400_000) }
        set("Owl Night") { it.copy(status = "shelved", statusAt = at(6, 1, 10, 0)) }
    }

    private fun choose(id: String, value: String) = ToolsStore.update(ToolPlans.Journal) { it.withValue(ToolPlans.Journal, id, value) }
    private fun layout(id: String) = ToolsStore.update(ToolPlans.Journal) { it.withLayout(ToolPlans.Journal, id) }
    private fun hills(on: Boolean) = layout(if (on) ToolPlans.HILLS else ToolPlans.ART)

    /** The two other layouts, each on its three spans, with the highlight in the day once. */
    private fun layouts(name: String, tag: String, theme: String = "") {
        open(tag, theme = theme, year = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        for ((id, what) in listOf(ToolPlans.HOURS to "hours", ToolPlans.HILLS to "hills")) {
            rule.runOnUiThread { layout(id); JournalUi.pickSpan(StatSpan.Week); JournalUi.goDay(today) }; settle(2500)
            save("$name-$what-week")
            // On the hours the days stand under one another, over the hills side by side.
            key(if (id == ToolPlans.HOURS) up else before); assertEquals(day(23), JournalUi.day)
            key(if (id == ToolPlans.HOURS) before else up); assertEquals("a week back", day(16), JournalUi.day)
            rule.runOnUiThread { JournalUi.goDay(today) }; settle()
            key(a); assertTrue(JournalUi.inDay); save("$name-$what-week-in"); key(b)
            press(Button.R1); settle(2000); save("$name-$what-month")
            press(Button.R1); settle(2000); save("$name-$what-year")
            key(if (id == ToolPlans.HOURS) up else before); assertEquals(11, JournalUi.day.monthValue)
        }
        rule.runOnUiThread { layout(ToolPlans.ART) }
    }
    @Test fun layoutsEnglish() = layouts("two", "en")
    @Test fun layoutsArabicPaper() = layouts("paper", "ar", "paper")
    @Test fun layoutsWide() { panel = Triple(960, 540, 369f / 320f); layouts("one169", "en") }
    @Test fun layoutsSmall() { panel = Triple(640, 480, 1.5f); layouts("one640", "en") }
    @Test fun layoutsLarge() { words = 1.3f; layouts("large", "fr") }

    private fun open(tag: String, one: Boolean = panel != null, fresh: Boolean = false, theme: String = "", year: Boolean = false, alone: (@Composable () -> Unit)? = null) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves").let { l -> if (theme.isEmpty()) l else l.copy(theme = theme) }) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close(); StatusSorter.close()
        Places.closeAll()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }
        JournalData.clock = { today }
        JournalData.weekStart = DayOfWeek.MONDAY
        JournalData.extraPictures = emptyList(); GameFeats.extra = emptyList()
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, statusAt = 0, finishedAt = 0, timeToBeat = null) } })
        HomeStore.editSessions { emptyList() }
        ExtrasStore.updateNotes { it.copy(sessions = emptyMap(), games = emptyMap()) }
        if (!fresh) { if (year) year() else december() }
        StatsData.gather()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // A panel is as large as it says it is: the pages for a small screen ask that (oneNarrow).
            val conf = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current).apply { fontScale = words; panel?.let { screenWidthDp = (it.first / it.third).toInt(); screenHeightDp = (it.second / it.third).toInt() } }
            CompositionLocalProvider(LocalDensity provides Density(if (alone != null) 1f else panel?.third ?: (scale * 369f / 320f), words), androidx.compose.ui.platform.LocalConfiguration provides conf, LocalLibraryGuest provides true) {
                if (alone != null) { Themes.Driver(); TandemTheme { alone() } } else
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (panel?.first ?: (scale * if (one) 1580 else 960)).toDp() }).then(panel?.let { p -> Modifier.height(with(d) { p.second.toDp() }) } ?: Modifier.fillMaxHeight()).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (!one) Box(Modifier.width(with(d) { (scale * 620).toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val next get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
    private val before get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
    private fun key(code: Int) { rule.runOnUiThread { JournalUi.onKey(code, true, 0); JournalUi.onKey(code, false, 0) }; settle(600) }
    /** The words at [tag], also where they get smaller to fit and stand a level below it. */
    private fun said(tag: String): String {
        val t = androidx.compose.ui.semantics.SemanticsProperties.Text
        val n = rule.onNodeWithTag(tag).fetchSemanticsNode()
        return (if (t in n.config) n else n.children.first()).config[t].joinToString("") { it.text }
    }
    private fun press(b: Button) { rule.runOnUiThread { JournalUi.onButton(b) }; settle(900) }
    private fun menu(id: String) { press(Button.Y); assertTrue(ToolMenu.isOf(JournalUi.MENU)); rule.runOnUiThread { ToolMenu.pick(id) }; settle(1500) }
    private fun time(minutes: Int) = formatPlayLong(minutes * 60L)
    private fun says(tag: String, text: String) = rule.onNode(hasTestTag(tag) and (hasText(text) or androidx.compose.ui.test.hasAnyDescendant(hasText(text))), useUnmergedTree = true).assertExists()
    private fun names() = JournalUi.scene.hills.map { it.name }
    private fun rings() = rule.onAllNodesWithTag("journal-day-on").fetchSemanticsNodes().size

    private fun pages(tag: String) {
        open(tag)
        // It opens on the month of the latest day played, that day's sittings and note on the other screen; L1 is its week.
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue(JournalUi.showing)
        assertEquals(StatSpan.Month to day(22), JournalUi.span to JournalUi.day)
        says("journal-date", JournalText.weekday(day(22)))
        assertEquals("one day of the calendar is highlighted", 1, rings())
        save("m-0-opens")
        press(Button.L1)
        assertEquals(StatSpan.Week to day(22), JournalUi.span to JournalUi.day)
        says("journal-date", JournalText.weekday(day(22)))
        says("journal-time", time(45 + 40 + 30))
        assertEquals("two sittings, a note, what was earned and a picture", 5, rule.onAllNodesWithTag("journal-item").fetchSemanticsNodes().size)
        save("w-1-week")
        assertEquals("the week has its seven days", 7, rule.onAllNodesWithTag("journal-day").fetchSemanticsNodes().size)

        // Over the days, and not past today.
        key(next); assertEquals(day(23), JournalUi.day)
        save("w-2-nothing-played")
        key(next); key(next); assertEquals("no day after today", today, JournalUi.day)
        // Past the first day of the week is the week before.
        repeat(5) { key(before) }
        assertEquals(day(19), JournalUi.day)
        save("w-3-week-before")

        // A goes into the day; down over its lines.
        key(a)
        assertTrue(JournalUi.inDay)
        assertEquals(game("Coral Quest").key, JournalUi.session?.k)
        save("w-4-in-the-day")
        val drift = JournalData.days[day(19)]!!.sessions.last()
        while (JournalUi.session != drift) key(down)
        press(Button.Y); assertTrue(ToolMenu.isOf(JournalUi.MENU)); save("w-5-menu"); rule.runOnUiThread { ToolMenu.close() }; settle()
        // The sitting's note and editing, the game's note, one game alone.
        menu("note"); assertNotNull(TextEntry.request)
        rule.runOnUiThread { TextEntry.request!!.onDone("Rowed out at night."); TextEntry.request = null }; settle()
        assertEquals("Rowed out at night.", ExtrasStore.notes.sessions["${drift.k}@${drift.s}"])
        menu("edit"); assertEquals(drift, PlaySessions.menuFor)
        // Its length changed there shows on the page at once.
        rule.runOnUiThread { PlaySessions.close(); PlaySessions.setLength(drift, 50 * 60L) }; settle()
        said("journal-line").let { assertTrue(it, time(155) in it) }
        menu("game")
        rule.runOnUiThread { TextEntry.request!!.onDone("An island that moves."); TextEntry.request = null }; settle()
        assertEquals("An island that moves.", ExtrasStore.notes.games[game("Drift Island").key])
        menu("only")
        assertEquals(setOf(drift.k), JournalData.days.values.flatMap { it.games }.toSet())
        rule.onNodeWithTag("journal-game-note").assertExists()
        save("w-6-one-game")
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertTrue(JournalUi.open && JournalUi.only == null && !JournalUi.inDay)

        // R1: the month, then the year, and no further; the day stays.
        press(Button.R1); assertEquals(StatSpan.Month to day(19), JournalUi.span to JournalUi.day)
        assertEquals(1, rings()); save("m-1-month")
        val sum = JournalDays.sum(YearMonth.of(2026, 12), JournalData.days, today)
        says("journal-time", formatPlayLong(sum.seconds))
        key(a); assertEquals("one highlight, in the day", 0, rings()); save("m-2-in-the-day"); key(b)
        rule.runOnUiThread { choose(ToolPlans.DAY_SHOWS, ToolPlans.EVERY) }; settle(2000); save("m-3-every-game"); rule.runOnUiThread { choose(ToolPlans.DAY_SHOWS, ToolPlans.MAIN) }
        repeat(3) { key(up) }; assertEquals("up from the first week is the month before", 11, JournalUi.day.monthValue)
        save("m-4-november")
        rule.runOnUiThread { JournalUi.goDay(day(19)) }; settle()
        press(Button.R1); press(Button.R1); assertEquals(StatSpan.Year, JournalUi.span)
        save("y-1-year")
        key(before); assertEquals(11, JournalUi.day.monthValue)
        key(a); save("y-2-in-the-month")
        val first = (JournalUi.item as DayItem.Played).hill.key
        key(a); assertEquals("a game of the month: its days alone", first, JournalUi.only)
        key(b); assertTrue(JournalUi.only == null && JournalUi.open)
        press(Button.L1); press(Button.L1); assertEquals(StatSpan.Week, JournalUi.span)

        // A note whose sitting is gone stands on its day, and can be opened there.
        rule.runOnUiThread { JournalUi.goDay(day(9)) }; settle()
        assertTrue(JournalData.days[day(9)] == null)
        rule.onNodeWithTag("journal-note", useUnmergedTree = true).assertExists()
        key(a); save("w-7-loose-note"); key(a)
        assertNotNull(TextEntry.request)
        rule.runOnUiThread { TextEntry.request = null }; settle()
        // A panel that showed a sitting leads to its day.
        rule.runOnUiThread { JournalUi.want(at(11, 20, 0)) }; settle()
        assertEquals(day(11), JournalUi.day)

        // Clearing asks first.
        menu("clear")
        assertNotNull("clearing is held for", Confirm.request)
        assertTrue(HomeStore.sessions.isNotEmpty())
        rule.runOnUiThread { Confirm.request = null; PlaySessions.clear(HomeStore.sessions) }; settle(2000)
        assertTrue(JournalData.days.isEmpty())
        // B leaves on its press; the rest of that press goes nowhere. A held Y finds no tile to pick up.
        assertFalse("the page has Y to itself", gridCanGrab())
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(JournalUi.onKey(b, true, 0), !JournalUi.open, JournalUi.onKey(b, true, 1), JournalUi.onKey(b, false, 0), !JournalUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
    }

    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")

    /** Every span as it opens, the week in both its looks, and in the day. */
    private fun spans(name: String) {
        rule.runOnUiThread { hills(false); JournalUi.show(StatSpan.Week); JournalUi.goDay(day(22)) }; settle(3000)
        save("$name-week")
        key(a); key(down); save("$name-week-in"); rule.runOnUiThread { JournalUi.back() }; settle()
        rule.runOnUiThread { hills(true) }; settle(2500); save("$name-week-hills"); rule.runOnUiThread { hills(false) }
        for (span in listOf(StatSpan.Month, StatSpan.Year)) { rule.runOnUiThread { JournalUi.pickSpan(span) }; settle(2500); save("$name-${span.name.lowercase()}") }
        press(Button.Y); save("$name-menu"); rule.runOnUiThread { ToolMenu.close(); JournalUi.pickSpan(StatSpan.Week) }; settle()
    }

    /** All time, by system, by status, and one status. */
    private fun lists(name: String) {
        for ((id, step) in listOf("all" to StatStep.All, "systems" to StatStep.Systems, "library" to StatStep.Library)) {
            rule.runOnUiThread { JournalUi.stepIn(step) }; settle(2500)
            assertEquals(step, JournalUi.step)
            save("$name-$id")
        }
        rule.runOnUiThread { while (JournalUi.step != null) JournalUi.back() }; settle()
        assertTrue(JournalUi.open)
    }

    private fun look(name: String, tag: String, theme: String = "", all: Boolean = true) { open(tag, theme = theme, year = true); spans(name); if (all) lists(name) }
    @Test fun yearEnglish() = look("two", "en")
    @Test fun yearArabic() = look("two", "ar")
    @Test fun spanish() = look("two", "es", all = false)
    @Test fun french() = look("two", "fr", all = false)
    @Test fun japanese() = look("two", "ja", all = false)
    @Test fun portuguese() = look("two", "pt-BR", all = false)
    @Test fun chinese() = look("two", "zh-CN", all = false)
    @Test fun large() { words = 1.3f; look("large", "en") }
    @Test fun lightPaper() = look("paper", "en", "paper")
    @Test fun lightPaperArabic() = look("paper", "ar", "paper", all = false)
    @Test fun lightMist() = look("mist", "en", "mist", all = false)
    @Test fun oled() = look("oled", "en", "oled", all = false)
    @Test fun oneWide() { panel = Triple(960, 540, 369f / 320f); look("one169", "en") }
    @Test fun oneWideArabic() { panel = Triple(960, 540, 369f / 320f); look("one169", "ar", all = false) }
    @Test fun oneFourThree() { panel = Triple(720, 540, 1.2f); look("one720", "en") }
    @Test fun oneSmall() { panel = Triple(640, 480, 1.5f); look("one640", "en") }
    @Test fun oneSmallArabic() { panel = Triple(640, 480, 1.5f); look("one640", "ar") }
    @Test fun oneSmallPaper() { panel = Triple(640, 480, 1.5f); look("one640paper", "en", "paper", all = false) }
    @Test fun oneSmallLarge() { panel = Triple(640, 480, 1.5f); words = 1.3f; look("one640large", "fr", all = false) }

    /** What the lists say and lead to; A on a status is a step further in, B back to where it was. */
    @Test fun theLists() {
        open("en", year = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        menu("all"); assertEquals(StatStep.All, JournalUi.step)
        assertEquals(PlayFacts.total().all, JournalUi.scene.hills.sumOf { it.amount })
        menu("systems"); assertTrue(names().size >= 3)
        menu("library")
        key(down); val shelf = JournalUi.hill?.name
        key(a); assertTrue(JournalUi.step is StatStep.Status); save("l-1-status")
        key(b); assertEquals(StatStep.Library to shelf, JournalUi.step to JournalUi.hill?.name)
        rule.runOnUiThread { JournalUi.goTo(names().lastIndex) }; settle()
        assertEquals(StatStep.UNSORTED, JournalUi.hill?.key)
        key(a); assertNotNull(StatusSorter.queue)
        rule.runOnUiThread { StatusSorter.close(); JournalUi.back() }; settle()
        assertTrue(JournalUi.step == null && JournalUi.open)
        // Its choices, tried on the page itself.
        menu("layout"); assertEquals(ToolPlans.Journal, ToolChange.plan); save("l-2-options")
        rule.runOnUiThread { ToolChange.drop() }; settle()
    }

    /** The hard ones: one day, a full week and month, forty games, two minutes, and nothing this week. */
    private fun edges(tag: String, name: String) {
        open(tag, fresh = true)
        fun s(g: Game, date: LocalDate, hour: Int, minutes: Int) = PlaySession(g.key, date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), minutes * 60L)
        val games = Libraries.games
        val dec = LocalDate.of(2026, 12, 1)
        fun look(what: String, span: StatSpan, l: List<PlaySession>, back: Int = 0) {
            rule.runOnUiThread { Places.closeAll(); HomeStore.editSessions { l } }; settle(300)
            rule.runOnUiThread { JournalUi.show(); JournalUi.pickSpan(span); repeat(back) { JournalUi.turn(-1) } }; settle(2500); save("$name-$what")
            if (span == StatSpan.Week) { rule.runOnUiThread { hills(true) }; settle(1500); save("$name-$what-hills"); rule.runOnUiThread { hills(false) } }
        }
        look("one-day-week", StatSpan.Week, listOf(s(games[0], today, 1, 2)))
        look("full-week", StatSpan.Week, (0..6).flatMap { d -> listOf(s(games[d % 4], day(14).plusDays(d.toLong()), 9 + d * 2, 1 + d * 37 % 150), s(games[4], day(14).plusDays(d.toLong()), 23, 90)) })
        look("many-sittings", StatSpan.Week, (0 until 24).map { s(games[it % 9], day(23), it, 5 + it * 7 % 30) })
        look("full-month", StatSpan.Month, (0 until 30).flatMap { d -> listOf(s(games[d % 5], dec.minusMonths(1).plusDays(d.toLong()), 18, 20 + d * 17 % 90), s(games[(d + 2) % 6], dec.minusMonths(1).plusDays(d.toLong()), 21, 5 + d * 11 % 60)) })
        look("one-month-year", StatSpan.Year, listOf(s(games[0], dec.plusDays(8), 19, 85), s(games[1], dec.plusDays(9), 21, 25)))
        look("forty-games-year", StatSpan.Year, (0 until 340).map { d -> s(games[(d * d + d / 9) % minOf(40, games.size)], LocalDate.of(2026, 1, 3).plusDays(d.toLong()), 10 + d % 13, 10 + d * 23 % 140) })
    }
    @Test fun edgesEnglish() = edges("en", "edge")
    @Test fun edgesArabic() = edges("ar", "edge")
    @Test fun edgesSmall() { panel = Triple(640, 480, 1.5f); edges("en", "edge-640") }

    /** Five thousand sittings: the pages open and turn as with a few. */
    @Test fun fiveThousand() {
        open("en", fresh = true)
        val games = Libraries.games
        rule.runOnUiThread { HomeStore.editSessions { (0 until 5000).map { i -> PlaySession(games[i * 7 % games.size].key, at(today.minusDays(i / 4L)) + (i % 4) * 7_200_000L, 600L + i * 37 % 5400) } }; StatsData.gather() }; settle(2000)
        val t = System.nanoTime()
        rule.runOnUiThread { JournalUi.show() }; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        val ms = (System.nanoTime() - t) / 1_000_000
        settle(2500); save("many-month"); press(Button.L1); save("many-week"); press(Button.R1); press(Button.R1); save("many-year")
        File(dir, "open-time.txt").writeText("$ms ms to the first frame, on the machine that ran the tests")
        assertTrue("$ms ms", ms < 2500)
    }

    /** Frames a sixtieth of a second apart of what moves: over the days, another week, the spans, into the day. */
    private fun film(prefix: String) {
        open("en", year = true)
        rule.runOnUiThread { JournalUi.show(StatSpan.Week) }; settle(3000)
        fun frames(name: String, n: Int, press: () -> Unit) {
            pastFades(); rule.runOnUiThread(press)
            repeat(n) { i -> Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); save("$prefix-$name-${"%02d".format(i)}", still = false) }
            settle()
        }
        frames("1-day", 14) { JournalUi.goDay(day(22)) }
        frames("2-week", 20) { JournalUi.turn(-1) }
        frames("3-month", 14) { JournalUi.pickSpan(StatSpan.Month) }
        frames("4-year", 14) { JournalUi.pickSpan(StatSpan.Year) }
        rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Week) }; settle()
        frames("5-into", 10) { JournalUi.act() }
    }
    @Test fun film() = film("film")
    @Test fun filmSmall() { panel = Triple(640, 480, 1.5f); film("film-640") }

    /** Frame by frame from a day without play to one with: its name and its lines come together, the lines at their own height at once. */
    @Test fun aDayComesInOneFrame() {
        open("en")
        rule.runOnUiThread { JournalUi.show(StatSpan.Month) }
        rule.runOnUiThread { JournalUi.goDay(day(19)) }; settle(3000)
        fun lines() = rule.onAllNodesWithTag("journal-item").fetchSemanticsNodes().map { it.size.height }
        fun named(d: LocalDate) = rule.onAllNodesWithText(JournalText.weekday(d)).fetchSemanticsNodes().isNotEmpty()
        val whole = lines()
        assertTrue(whole.size > 1)
        rule.runOnUiThread { JournalUi.goDay(day(3)) }; settle()
        assertEquals(emptyList<Int>(), lines())
        for ((to, want) in listOf(day(19) to whole, day(3) to emptyList())) {
            rule.runOnUiThread { JournalUi.goDay(to) }
            var seen = 0
            repeat(10) { n ->
                Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val there = named(to)
                assertEquals("frame $n of $to", if (there) want else if (to == day(3)) whole else emptyList(), lines())
                if (there) seen++
            }
            assertTrue("it came", seen > 5)
        }
    }

    /** Months turned faster than one slides, and turned round halfway: the calendar never has a hole where a month should be. */
    @Test fun monthsPressedFastLeaveNoHole() {
        open("en")
        rule.runOnUiThread { JournalUi.show(StatSpan.Month); JournalUi.goDay(day(16)) }; settle(3000)
        fun tiles() = rule.onAllNodesWithTag("journal-day").fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f && it.height > 0f }
        // Seen from above: how much of the width has a day of some month in it. Months have weeks of other heights.
        val rest = tiles()
        fun filled(): Double {
            var end = 0f; var sum = 0.0
            for (r in tiles().sortedBy { it.left }) { if (r.right > end) { sum += r.right - maxOf(end, r.left); end = r.right } }
            return sum
        }
        val whole = filled()
        assertTrue("a week fills it", whole > rest.maxOf { it.width } * 6.9)
        val way = mutableListOf<Int>()
        for (by in listOf(-1, -1, -1, 1, -1, 1, 1)) {
            rule.runOnUiThread { JournalUi.goMonth(by) }
            repeat(5) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); way += (filled() * 100 / whole).toInt() }
        }
        assertTrue("$way", way.min() >= 80)
    }

    /** Pictures of [part] can't be read the first [times] times. */
    private fun unreadable(part: String, times: Int) {
        val left = java.util.concurrent.ConcurrentHashMap<String, Int>()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(ctx).components {
            add(object : coil.intercept.Interceptor {
                override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult {
                    val r = chain.request
                    val again = part in r.data.toString() && left.merge("${r.memoryCacheKey}", 1, Int::plus)!! <= times
                    return if (again) coil.request.ErrorResult(null, r, java.io.IOException("being written")) else chain.proceed(r)
                }
            })
        }.build())
    }
    /** Lantern Bay's cover is as [right] says within ten seconds; the waits between two readings are real ones. */
    private fun waited(right: (DayCover?) -> Boolean): Boolean {
        repeat(100) {
            var c: DayCover? = null
            rule.runOnUiThread { c = JournalCovers.of(rule.activity, game("Lantern Bay").key) }
            if (right(c)) return true
            settle(100); Thread.sleep(100)
        }
        return false
    }
    private fun plain() = rule.onAllNodesWithTag("journal-plain", useUnmergedTree = true).fetchSemanticsNodes()

    /** A cover that can't be read for a moment comes a moment later: the game isn't without one until the Journal closes. */
    @Test fun aCoverThatFailsOnceStillComes() {
        open("en")
        unreadable("Lantern-Bay", 2)
        rule.runOnUiThread { JournalUi.show(StatSpan.Month) }; settle(3000)
        assertTrue("it is read again and comes", waited { it != null && it !== JournalCovers.None })
        assertEquals(0, plain().size)
    }

    /** A game with no picture to read: its name stands whole under the day's number. */
    private fun named(tag: String) {
        open(tag)
        unreadable("Lantern-Bay", Int.MAX_VALUE)
        rule.runOnUiThread { JournalUi.show(StatSpan.Month) }; settle(3000)
        assertTrue("it counts as none in the end", waited { it === JournalCovers.None })
        settle()
        namesClear()
        save("n-1-no-cover")
    }
    private fun namesClear() {
        // Tiles of a new size ask for the cover once more before it counts as none.
        repeat(60) { if (plain().count { it.boundsInRoot.width > 0f } < 3) { settle(100); Thread.sleep(100) } }
        val days = plain().map { it.boundsInRoot }.filter { it.width > 0f }
        assertTrue("the three days are there", days.size >= 3)
        val names = rule.onAllNodesWithTag("journal-plain-name", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }
        assertEquals(days.size, names.size)
        for (n in names) { val d = days.first { it.contains(n.center) }; assertTrue("$n in $d", n.top >= d.top + 20f && n.bottom <= d.bottom && n.left >= d.left && n.right <= d.right) }
    }
    @Test fun aGameWithoutACoverKeepsItsName() = named("en")
    @Test fun aGameWithoutACoverKeepsItsNameArabic() = named("ar")

    /** One decode serves tall days and square rows: in each a box keeps its top, where its title is. */
    @Test fun aBoxKeepsItsTop() {
        val box = DayCover(androidx.compose.ui.graphics.ImageBitmap(200, 300), androidx.compose.ui.BiasAlignment(0f, 0f), whole = false, box = true)
        for ((w, h) in listOf(130f to 144f, 60f to 60f, 70f to 40f)) assertEquals("$w x $h", -1f, box.biasY(w, h))
    }

    private fun newPlayer(tag: String, name: String = "new") {
        open(tag, fresh = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        rule.onNodeWithTag("journal-empty").assertTextEquals(Tx.s(R.string.journal_empty))
        save("$name-month")
        press(Button.L1); save("$name-week"); press(Button.R1); press(Button.R1); save("$name-year")
        key(a)
        assertTrue("something to play instead", PlayNextUi.showing && !JournalUi.open)
    }
    @Test fun newPlayerEnglish() = newPlayer("en")
    @Test fun newPlayerArabic() = newPlayer("ar")
    @Test fun newPlayerSmall() { panel = Triple(640, 480, 1.5f); newPlayer("en", "new-640") }

    /** A game's menu over the Journal is about the game: not about the home's button that lies hidden under the page. */
    @Test fun aGamesMenuLeavesTheHomeAlone() {
        open("en")
        // Such a button, somewhere under the page.
        val held = Any()
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000)
        assertTrue(PlaceCover.covers(ScreenSlot.Top))
        ActionMenu.originLit = held
        key(a); key(a); settle(1500)
        assertNotNull(Nav.menuFor)
        assertFalse("the hidden button is not what the menu is about", ActionMenu.about === held)
        rule.onAllNodesWithText(Tx.s(R.string.common_choose)).fetchSemanticsNodes().let { assertTrue("the buttons are the menu's", it.isNotEmpty()) }
        save("g-1-game-menu")
        rule.runOnUiThread { Nav.closeMenus(); JournalUi.close() }; settle(2000)
        ActionMenu.originLit = null
    }

    /** With one screen the page's buttons give way to the menu's own at the foot: none of them half seen beside it. */
    @Test fun aGamesMenuHidesNoButtons() {
        panel = Triple(640, 480, 1.5f); open("en")
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000)
        val foot = hasAnyAncestor(hasTestTag(LIFT_FOOT_TAG))
        fun said(own: Boolean) = listOf(R.string.common_choose, R.string.common_back).sumOf { rule.onAllNodes((hasText(Tx.s(it)) or hasContentDescription(": " + Tx.s(it), substring = true)) and (if (own) foot else !foot)).fetchSemanticsNodes().size }
        assertTrue(said(false) > 0)
        assertEquals(0, said(true))
        key(a); key(a); settle(1500)
        assertNotNull(Nav.menuFor)
        assertEquals(0, said(false))
        assertTrue(said(true) > 0)
        rule.runOnUiThread { Nav.closeMenus(); JournalUi.close() }; settle(2000)
    }

    /** The Journal's card on the system bar's panel. */
    private fun card(tag: String, name: String, theme: String = "", wide: Boolean = false) {
        val size = if (wide) 800 to 400 else 640 to 480
        open(tag, theme = theme, year = true) { Box(Modifier.size(size.first.dp, size.second.dp).background(Palette.NightDeep)) { SystemBarPreview("journal") } }
        rule.onNodeWithTag("journal-card-week", useUnmergedTree = true).assertExists()
        save("card-$name")
    }
    @Test fun cardEnglish() = card("en", "two")
    @Test fun cardArabicPaper() = card("ar", "paper", "paper")
    @Test fun cardWide() = card("en", "wide", wide = true)

    /** Less than the time before is said without alarm while the week, month or year is still running. */
    @Test fun aRunningWeekIsNotScolded() {
        open("en")
        for (span in StatSpan.entries) {
            val now = StatsText.time(StatTimes.back(span, 0, today, JournalData.first))
            assertTrue("$span", now.way >= 0 && now.hills.all { it.way >= 0 })
        }
        val last = StatsText.time(StatTimes.back(StatSpan.Week, 1, today, JournalData.first))
        assertTrue("over, it may say so", (listOf(last.way) + last.hills.map { it.way }).any { it < 0 })
    }

    /** "At least" never says more than there is; "about" goes to the nearer half hour; under an hour it is the minutes. */
    @Test fun backlogHoursAtTheBorders() {
        assertEquals(3599L, StatsText.roughly(3599, down = true))
        assertEquals(3600L, StatsText.roughly(3600 + 1799, down = true))
        assertEquals(5400L, StatsText.roughly(5400, down = true))
        assertEquals(3600L, StatsText.roughly(3600 + 899, down = false))
        assertEquals(5400L, StatsText.roughly(3600 + 900, down = false))
    }

    /**
     * Long names: titles of forty letters and more, in the languages whose words run longest and in Arabic. Every tab
     * and step keeps its names apart and its bars in one column ([tidy], on each picture).
     */
    private fun longNames(tag: String) {
        open(tag)
        val long = mapOf(
            "Coral Quest" to "The Legend of Lanterns: Harbour of Time", "Tiny Tactics" to "Tiny Tactics Advance: The Clockwork Campaign",
            "Comet Courier" to "Comet Courier and the Midnight Post Office", "Star Kite Racing" to "Star Kite Racing Double Dash Deluxe Edition",
            "Meadow Makers" to if (tag == "ar") "صانعو المروج: حكاية القرية الصغيرة والنهر الطويل" else "Meadow Makers: A Wonderful Little Village Life",
            "Lantern Bay" to "Lantern Bay Chronicles: Definitive Edition", "Drift Island" to "Drift Island 2: Return to the Archipelago",
        )
        for ((was, now) in long) Store.update(game(was).key) { it.copy(title = now) }
        try { spans("long"); lists("long") } finally {
            rule.runOnUiThread { Places.closeAll() }
            for (was in long.keys) Store.update(Libraries.games.first { it.fileTitle == was }.key) { it.copy(title = null) }
        }
    }

    @Test fun longNamesEnglish() = longNames("en")
    @Test fun longNamesArabic() = longNames("ar")
    @Test fun longNamesSmall() { panel = Triple(640, 480, 1.5f); longNames("fr") }

    /** Save picture writes the top screen as a picture the Gallery finds; the Journal's export writes both files. */
    @Test fun savesThePictureAndTheFiles() {
        open("en", year = true)
        fun waitFor(what: String, done: () -> Boolean) {
            repeat(80) { if (done()) return; settle(200); if (it % 8 == 0) SettingsClarityShot.picture(rule.activity).recycle(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(40) }
            assertTrue(what, done())
        }
        rule.runOnUiThread { JournalUi.show(StatSpan.Week) }; settle(3000)
        JournalUi.saved = null
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ToolMenu.pick("save") }
        // Here nothing is drawn until a picture is asked for: one frame as the device has it.
        Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        SettingsClarityShot.picture(rule.activity).recycle()
        waitFor("no picture was saved") { JournalUi.saved != null || org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").orEmpty().any { it.msg == "journal picture" } }
        assertNotNull("the picture failed: " + org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").orEmpty().filter { it.msg == "journal picture" }.map { it.throwable }, JournalUi.saved)
        val f = JournalUi.saved!!
        assertTrue("in the Gallery's folder: $f", f.parentFile!!.path.endsWith("ROMs/screenshots") && f.name.endsWith(".png"))
        val pic = android.graphics.BitmapFactory.decodeFile(f.path)
        assertNotNull("the file is a picture", pic)
        assertEquals("a sheet of its own size", 1920 to 1080, pic.width to pic.height)
        // Not an empty picture, and without the menu that asked for it: the hills' own colours are in it.
        val seen = HashSet<Int>()
        for (x in 0 until pic.width step 16) for (y in 0 until pic.height step 16) seen += pic.getPixel(x, y) and 0xF0F0F0
        assertTrue("the picture has ${seen.size} colours", seen.size > 40)
        f.copyTo(File(dir, "saved-picture-en.png"), overwrite = true)
        for (span in listOf(StatSpan.Month, StatSpan.Year)) {
            JournalUi.saved = null
            rule.runOnUiThread { JournalUi.pickSpan(span) }; settle(1500)
            rule.runOnUiThread { JournalUi.more(); ToolMenu.pick("save") }
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            SettingsClarityShot.picture(rule.activity).recycle()
            waitFor("no picture of the $span") { JournalUi.saved != null }
            JournalUi.saved!!.copyTo(File(dir, "saved-${span.name.lowercase()}-en.png"), overwrite = true)
        }
        rule.runOnUiThread { Places.closeAll() }; settle()

        // The export, from the Journal's menu: one row a game played, one row a session, the times in minutes.
        val out = File(io.github.zahakj.tandem.Library.romsDir, "tandem")
        File(out, "play-stats.csv").delete(); File(out, "play-sessions.csv").delete()
        rule.runOnUiThread { JournalUi.show() }; settle(2500)
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ToolMenu.pick("export") }; settle()
        waitFor("no files were written") { File(out, "play-sessions.csv").length() > 0 && File(out, "play-stats.csv").length() > 0 }
        val games = File(out, "play-stats.csv").readLines()
        val sessions = File(out, "play-sessions.csv").readLines()
        assertEquals("Title,System,File,Minutes played,Times played,Last played", games.first())
        assertEquals("Title,System,Started,Minutes", sessions.first())
        assertEquals(HomeStore.sessions.size, sessions.size - 1)
        assertEquals("every minute of the sessions", HomeStore.sessions.sumOf { it.d / 60 }, sessions.drop(1).sumOf { it.substringAfterLast(',').toLong() })
        assertTrue("the most played first: ${games[1]}", games[1].startsWith("Meadow Makers,"))
        assertTrue("last played is when it was last started, as on the pages: ${games[1]}", games[1].endsWith(",2026-12-06 20:00"))
        assertEquals("its minutes", PlayFacts.total().all / 60, games.drop(1).sumOf { it.split(',')[3].toLong() })
        File(dir, "export-en.txt").writeText((games.take(4) + "" + sessions.take(4)).joinToString("\n"))
        rule.runOnUiThread { Places.closeAll() }; settle()
    }


    /** The places as one: only one of them ever open, and put away by B, by Home and by another screen. One total for all. */
    @Test fun threePlaces() {
        open("en", year = true)
        class Place(val name: String, val show: () -> Unit, val isOpen: () -> Boolean)
        val places = listOf(Place("play-next", { PlayNextUi.show() }, { PlayNextUi.showing }), Place("journal", { JournalUi.show() }, { JournalUi.showing }), Place("achievements", { AchievementsUi.show() }, { AchievementsUi.showing }))
        fun only(i: Int, what: String) = assertEquals(what, List(3) { it == i }, places.map { it.isOpen() })
        for ((b, to) in listOf(Button.R1 to 1, Button.L1 to 2)) { rule.runOnUiThread { PlayNextUi.show() }; settle(); rule.runOnUiThread { PlayNextUi.onButton(b) }; settle(900); only(to, "after $b"); rule.runOnUiThread { Places.closeAll() }; settle() }
        for ((i, p) in places.withIndex()) {
            rule.runOnUiThread { p.show() }; settle(900); only(i, p.name)
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertFalse("B in ${p.name}", Places.open)
            rule.runOnUiThread { p.show() }; settle(600)
            rule.runOnUiThread { Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) }; settle(600); assertFalse("Home puts ${p.name} away", Places.open)
            rule.runOnUiThread { p.show() }; settle(600); rule.runOnUiThread { Nav.goNow(Route.Widgets) }; settle(600); assertFalse("another screen puts ${p.name} away", Places.open)
            rule.runOnUiThread { while (Nav.back()) Unit }; settle(600)
        }
        val total = PlayFacts.total()
        assertEquals(total.all, total.sessions)
        assertEquals(total.all, StatsText.all().hills.sumOf { it.amount })
        rule.runOnUiThread { JournalUi.show() }; settle(600)
        assertEquals("the Journal's days", total.sessions, JournalData.days.values.sumOf { it.seconds })
        // Time without a session has no day: the Journal's sums stay its sessions'.
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 2 * 3600) }; settle()
        assertEquals(total.sessions, JournalData.days.values.sumOf { it.seconds })
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 0) }
        rule.runOnUiThread { Places.closeAll() }; settle()
        // The rule: each game's own total, and the sessions of a game that is gone.
        val sat = listOf(PlaySession("a/x", 0, 3600), PlaySession("a/gone", 0, 600))
        val ruled = PlayFacts.total(PlayTotals.perGame(mapOf("a/x" to 7200L, "a/y" to 0L), emptyMap(), sat), sat)
        assertEquals(7200L + 600L to 3600L + 600L, ruled.all to ruled.sessions)
    }

    /** The guide's pictures, at the Thor's own size with the made-up library: each screen by itself. */
    @Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
    @Test fun guidePictures() {
        scale = 2
        open("en", year = true)
        val out = File(dir, "guide").apply { mkdirs() }
        fun take(name: String) {
            pastFades()
            val b = SettingsClarityShot.picture(rule.activity)
            assertEquals(3160 to 1080, b.width to b.height)
            for ((part, x, w) in listOf(Triple("top", 0, 1920), Triple("bottom", 1920, 1240))) {
                val c = Bitmap.createBitmap(b, x, 0, w, 1080)
                File(out, "$name-$part.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
                c.recycle()
            }
            b.recycle()
        }
        io.github.zahakj.tandem.data.PlayNextStore.updateList { listOf("Pocket Orchard", "Tiny Tactics", "Rocket Rally").mapIndexed { i, t -> io.github.zahakj.tandem.data.UpNextEntry(game(t).key, null, 1L + i) } }
        rule.runOnUiThread { PlayNextUi.show() }; settle(4000); take("play-next")
        rule.runOnUiThread { Places.closeAll(); JournalUi.show(StatSpan.Week) }; settle(4000); take("journal")
        rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Month) }; settle(4000); take("journal-month")
        rule.runOnUiThread { JournalUi.pickSpan(StatSpan.Year) }; settle(4000); take("journal-year")
        rule.runOnUiThread { JournalUi.stepIn(StatStep.Library) }; settle(3000); take("journal-library")
        rule.runOnUiThread { Places.closeAll() }; settle()
    }

    /** In a light look a game without a picture has a name to read. */
    private fun readable(look: String) {
        open("en", theme = look); settle(1000)
        assertFalse(Themes.live.dark)
        for (s in listOf("switch2", "ps2", "gc", "gba", "gamegear", "nds", "snes", "atari7800", "gb", "gbc", "xbox", "saturn", "unknown")) for (c in groundColors(s, Palette.Night)) assertTrue("a name on $s: ${Contrast.ratio(groundInk, c)}", Contrast.ratio(groundInk, c) >= Contrast.BODY)
    }
    @Test fun lightPaperReads() = readable("paper")
    @Test fun lightMistReads() = readable("mist")
}
