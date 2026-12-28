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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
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
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * The Journal in the whole of Tandem, both screens side by side, over the made-up library with a made-up December:
 * journal/<what>-<language>.png. On the way it checks what the buttons do, and that Y edits, clears and exports.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class JournalShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "journal").apply { mkdirs() } }
    private lateinit var tag: String

    private fun game(title: String): Game = Libraries.games.first { it.title == title }
    private val today = LocalDate.of(2026, 12, 24)
    private fun at(day: Int, hour: Int, minute: Int) = LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    /** A picture's fade starts when it is first drawn and goes by the device's clock: past it, or the tiles look empty. */
    private fun pastFades() = repeat(2) { SettingsClarityShot.picture(rule.activity).recycle(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); settle(200) }

    private fun save(name: String) {
        pastFades()
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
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
        ExtrasStore.updateTrophies { it.copy(unlocked = emptyMap()) }
        JournalData.extraPictures = listOf(
            Shot(picture("comet", 0xFF5A2E66.toInt(), 0xFF2A1638.toInt()), at(22, 19, 30), "test", game("Comet Courier")),
            Shot(picture("coral-1", 0xFF1F6E78.toInt(), 0xFF0E3440.toInt()), at(19, 10, 40), "test", game("Coral Quest")),
            Shot(picture("coral-2", 0xFF2A8088.toInt(), 0xFF123C48.toInt()), at(19, 11, 0), "test", game("Coral Quest")),
        )
        val c = game("Comet Courier")
        val t = game("Tiny Tactics")
        TrophyFeats.extra =
            Feats.ofGame(FeatFrom.Retro, c.key, c.title, 1000, listOf(FeatItem("1", "Lamplighter", "Light every lamp on the pier.", true, at(22, 19, 45), 300), FeatItem("2", "Night shift", "Deliver after dark.", false, holders = 200))) +
            Feats.ofGame(FeatFrom.Retro, t.key, t.title, 500, listOf(FeatItem("1", "First win", "Win a battle.", true, at(19, 16, 10), 450), FeatItem("2", "Checkmate", "Win the last battle.", false, holders = 5)))
    }

    private fun lay(id: String) { io.github.zahakj.tandem.data.ToolsStore.update(JournalUi.plan) { it.withLayout(JournalUi.plan, id) }; JournalUi.relaid() }
    private fun every(on: Boolean) = io.github.zahakj.tandem.data.ToolsStore.update(JournalUi.plan) { it.withValue(JournalUi.plan, io.github.zahakj.tandem.data.ToolPlans.DAY_SHOWS, if (on) io.github.zahakj.tandem.data.ToolPlans.EVERY else io.github.zahakj.tandem.data.ToolPlans.MAIN) }
    private fun open(tag: String, one: Boolean = false, fresh: Boolean = false, size: Pair<Int, Int> = 1580 to 540, theme: String? = null) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves", theme = theme ?: it.look.theme)) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close()
        PlayNextUi.close(); TrophiesUi.close(); TrophyMore.close(); JournalUi.close(); lay(io.github.zahakj.tandem.data.ToolPlans.MONTH); every(false)
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        JournalData.clock = { today }
        JournalData.weekStart = DayOfWeek.MONDAY
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, finishedAt = 0, timeToBeat = null) } })
        if (fresh) {
            // Somebody who has just set Tandem up: nothing played, nothing written.
            HomeStore.editSessions { emptyList() }
            ExtrasStore.updateNotes { it.copy(sessions = emptyMap(), games = emptyMap()) }
            ExtrasStore.updateTrophies { it.copy(unlocked = emptyMap()) }
            JournalData.extraPictures = emptyList(); TrophyFeats.extra = emptyList()
        } else december()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (one) when (size.second) { 1080 -> 2.25f; 960 -> 2.25f; else -> 1.125f } else 369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (if (one) size.first else 960).toDp() }).height(with(d) { size.second.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (!one) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private fun key(code: Int) { rule.runOnUiThread { JournalUi.onKey(code, true, 0); JournalUi.onKey(code, false, 0) }; settle(600) }
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private fun day(n: Int) = LocalDate.of(2026, 12, n)

    private fun press(b: Button) { rule.runOnUiThread { JournalUi.onButton(b) }; settle(900) }
    private fun says(tag: String, text: String) = rule.onNode(androidx.compose.ui.test.hasTestTag(tag) and (androidx.compose.ui.test.hasText(text) or androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText(text))), useUnmergedTree = true).assertExists()
    /** The ring round the day in view is there to see, in its colour. */
    private fun ringed(): Boolean {
        val r = rule.onNodeWithTag("journal-day-on").fetchSemanticsNode().boundsInWindow
        val b = SettingsClarityShot.picture(rule.activity)
        fun near(c: Int) = listOf(16, 8, 0).all { kotlin.math.abs((c shr it and 255) - (chosenInk.toArgb() shr it and 255)) < 24 }
        return ((r.left - 12).toInt()..(r.left + 4).toInt()).any { x -> x in 0 until b.width && near(b.getPixel(x, r.center.y.toInt())) }.also { b.recycle() }
    }
    private fun line(minutes: Long, games: Int) = Tx.p(R.plurals.journal_day_line, games, formatPlayLong(minutes * 60), games)
    private val b = KeyEvent.KEYCODE_BUTTON_B

    private fun pages(tag: String) {
        open(tag)
        val next = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val before = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT

        // It opens on the latest day played, its month on the big screen and its sittings and note on the other.
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue(JournalUi.showing)
        assertEquals(day(22), JournalUi.day)
        says("journal-date", JournalText.date(day(22)))
        rule.onNodeWithTag("journal-line").assertTextEquals(line(70, 2))
        says("journal-month", JournalText.month(YearMonth.of(2026, 12)))
        val sum = JournalDays.sum(YearMonth.of(2026, 12), JournalData.days, today)
        assertEquals(HomeStore.sessions.filter { it.s >= at(1, 0, 0) }.sumOf { it.d }, sum.seconds)
        says("journal-time", formatPlayLong(sum.seconds))
        assertEquals("every game here has a cover", 0, plain().size)
        assertEquals("two sittings and a note", 3, rule.onAllNodesWithTag("journal-item").fetchSemanticsNodes().size)
        save("m-1-opens")

        // A day on is the 23rd, with nothing played; another is today, and there the calendar ends.
        key(next)
        assertEquals(day(23), JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_day_none))
        key(next); key(next)
        assertEquals("no day after today", today, JournalUi.day)
        save("m-2-today")

        // A week up, then on: the Saturday, three games.
        key(up); key(next); key(next)
        assertEquals(day(19), JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(line(125, 3))
        save("m-3-step")

        // A goes into the day; down over its sittings; the last line writes a note.
        key(a)
        assertTrue(JournalUi.inDay)
        assertEquals(game("Coral Quest").key, JournalUi.session?.k)
        key(down); key(down)
        val drift = JournalUi.session!!
        assertEquals(game("Drift Island").key, drift.k)
        save("m-4-in-the-day")
        // Y: the sitting's note and editing, the game's note and rating, one game alone, the CSV files and clearing.
        press(Button.Y)
        assertTrue(ToolMenu.isOf(JournalUi.MENU))
        save("m-5-more")
        rule.runOnUiThread { ToolMenu.pick("note") }; settle()
        assertNotNull(TextEntry.request)
        rule.runOnUiThread { TextEntry.request!!.onDone("Rowed out at night."); TextEntry.request = null }; settle()
        assertEquals("Rowed out at night.", ExtrasStore.notes.sessions["${drift.k}@${drift.s}"])
        press(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("edit") }; settle()
        assertEquals(drift, PlaySessions.menuFor)
        // Its length changed there shows on the page at once.
        rule.runOnUiThread { PlaySessions.close(); PlaySessions.setLength(drift, 50 * 60L) }; settle()
        rule.onNodeWithTag("journal-line").assertTextEquals(line(155, 3))
        press(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("game") }; settle()
        rule.runOnUiThread { TextEntry.request!!.onDone("An island that moves."); TextEntry.request = null }; settle()
        assertEquals("An island that moves.", ExtrasStore.notes.games[game("Drift Island").key])
        // One game alone, its note with it, and back.
        press(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("only") }; settle(2000)
        assertEquals(setOf(drift.k), JournalData.days.values.flatMap { it.games }.toSet())
        rule.onNodeWithTag("journal-game-note").assertExists()
        save("m-6-one-game")
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertTrue(JournalUi.open && JournalUi.only == null && !JournalUi.inDay)

        // Another month and back; none after this one.
        press(Button.L1)
        assertEquals(LocalDate.of(2026, 11, 19), JournalUi.day)
        says("journal-month", JournalText.month(YearMonth.of(2026, 11)))
        save("m-7-november")
        assertTrue("the ring came along", ringed())
        press(Button.L1)
        assertTrue("into a month made only now", ringed())
        press(Button.R1); press(Button.R1); press(Button.R1)
        assertTrue(ringed())
        assertEquals(day(19), JournalUi.day)

        // A note whose session is gone stands on its day, and can be opened there.
        rule.runOnUiThread { JournalUi.goDay(day(9)) }; settle()
        assertTrue(JournalData.days[day(9)] == null)
        rule.onNodeWithTag("journal-note", useUnmergedTree = true).assertTextEquals("Lent it to a friend.")
        key(a); save("m-8-loose-note"); key(a)
        assertNotNull(TextEntry.request)
        rule.runOnUiThread { TextEntry.request = null }; settle()

        // A panel that showed a session leads to its day.
        rule.runOnUiThread { JournalUi.want(at(11, 20, 0)) }; settle()
        assertEquals(day(11), JournalUi.day)

        // Every game of a day.
        rule.runOnUiThread { every(true); JournalUi.goDay(day(19)) }; settle(2000)
        save("m-9-every-game")
        rule.runOnUiThread { every(false) }

        // The other layouts.
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.DAY) }; settle(3000)
        rule.onNodeWithTag("journal-title").assertTextEquals(JournalText.weekday(day(19)))
        save("d-1-day")
        key(a); key(next)
        assertEquals(game("Tiny Tactics").key, JournalUi.session?.k)
        save("d-2-in-the-day")
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.PLAYED); JournalUi.goDay(day(22)) }; settle(3000)
        save("p-1-played")
        key(next)
        assertEquals("the next card is the day played before", day(21), JournalUi.day)
        key(before); key(before)
        assertEquals(day(22), JournalUi.day)
        repeat(4) { key(next) }
        save("p-2-further")
        key(a)
        assertTrue(JournalUi.inDay)
        rule.runOnUiThread { JournalUi.back(); lay("someone/else") }; settle()
        assertEquals("a layout nobody knows is the month", io.github.zahakj.tandem.data.ToolPlans.MONTH, JournalUi.layout)

        // Change layout: tried on the page itself, a draft until X saves it.
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.MONTH) }; settle()
        press(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("layout") }; settle()
        assertTrue(ToolChange.inTool)
        key(next); settle()
        assertEquals("tried at once", io.github.zahakj.tandem.data.ToolPlans.DAY, JournalUi.layout)
        save("c-1-change")
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertTrue(ToolChange.asking && JournalUi.open)
        rule.runOnUiThread { ToolChange.answer(1) }; settle()
        assertEquals("nothing kept", io.github.zahakj.tandem.data.ToolPlans.MONTH, JournalUi.layout)
        // Clearing asks first.
        press(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("clear") }; settle()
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

    /** The other languages, each layout once. */
    private fun look(tag: String) {
        open(tag)
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000); save("m-3-step")
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.DAY) }; settle(2500); save("d-1-day")
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.PLAYED) }; settle(2500); save("p-1-played")
    }
    @Test fun spanish() = look("es")
    @Test fun french() = look("fr")
    @Test fun japanese() = look("ja")
    @Test fun portuguese() = look("pt-BR")
    @Test fun chinese() = look("zh-CN")

    /** Frame by frame from a day without play to one with: its name and its lines come together, the lines at their own height at once. */
    @Test fun aDayComesInOneFrame() {
        open("en")
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000)
        fun lines() = rule.onAllNodesWithTag("journal-item").fetchSemanticsNodes().map { it.size.height }
        fun named(d: LocalDate) = rule.onAllNodesWithText(JournalText.date(d)).fetchSemanticsNodes().isNotEmpty()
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

    /** L1 and R1 pressed faster than a month slides, and turned round halfway: the calendar never has a hole where a month should be. */
    @Test fun monthsPressedFastLeaveNoHole() {
        open("en")
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(16)) }; settle(3000)
        fun tiles() = rule.onAllNodesWithTag("journal-day").fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f && it.height > 0f }
        // A line through the weeks in the middle, which every month fills from side to side.
        val rest = tiles()
        val y = (rest.minOf { it.top } + rest.maxOf { it.bottom }) / 2 + 12f
        fun filled() = tiles().filter { y > it.top && y < it.bottom }.sumOf { it.width.toDouble() }
        val whole = filled()
        assertTrue("the line crosses a week", whole > rest.first().width * 6)
        val way = mutableListOf<Int>()
        for (by in listOf(-1, -1, -1, 1, -1, 1, 1)) {
            rule.runOnUiThread { JournalUi.goMonth(by) }
            repeat(5) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); way += (filled() * 100 / whole).toInt() }
        }
        assertTrue("$way", way.min() >= 80)
    }

    /** Days played on a tall screen: the card is as wide as its cover needs, so no title loses its first and last letter. */
    @Config(sdk = [34], qualifiers = "w1280dp-h960dp-land-mdpi") @Test fun aPlayedCardShowsItsWholeCover() {
        open("en", one = true, size = 1280 to 960)
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.PLAYED); JournalUi.show() }; settle(3000)
        val covers = rule.onAllNodesWithTag("journal-played-cover", useUnmergedTree = true).fetchSemanticsNodes().map { it.size }
        assertTrue("cards are there", covers.isNotEmpty())
        for (c in covers) assertTrue("$c", c.height <= c.width * 1.53f)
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
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue("it is read again and comes", waited { it != null && it !== JournalCovers.None })
        assertEquals(0, plain().size)
    }

    /** A game with no picture to read: its name stands whole under the day's number. */
    private fun named(tag: String) {
        open(tag)
        unreadable("Lantern-Bay", Int.MAX_VALUE)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue("it counts as none in the end", waited { it === JournalCovers.None })
        settle()
        namesClear()
        save("n-1-no-cover")
        // The smaller calendar beside a day: the name still stands under the number.
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.DAY) }; settle(1500)
        namesClear()
        save("n-2-no-cover-small")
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

    /** Frame by frame from one day to another in the Day look: a picture is there all the way, never an empty screen. */
    @Config(sdk = [34], qualifiers = "w1280dp-h960dp-land-mdpi") @Test fun aDaysPictureNeverGoesOut() {
        open("en", one = true, size = 1280 to 960)
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.DAY); JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000)
        fun light(): Float {
            val all = SettingsClarityShot.picture(rule.activity)
            var sum = 0L; var n = 0
            for (x in 260 until 600 step 20) for (y in 120 until 420 step 20) { val c = all.getPixel(x, y); sum += (c shr 16 and 255) + (c shr 8 and 255) + (c and 255); n++ }
            all.recycle()
            return sum / (n * 3f)
        }
        val from = light()
        rule.runOnUiThread { JournalUi.goDay(day(22)) }
        val way = List(24) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); light() }
        settle(2000)
        val least = minOf(from, light())
        assertTrue("a picture is there at both ends: $least", least > 12f)
        assertTrue("$way, at least $least", way.min() > least * 0.7f)
    }

    private fun newPlayer(tag: String) {
        open(tag, fresh = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertEquals(today, JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_day_none))
        rule.onNodeWithTag("journal-empty").assertTextEquals(Tx.s(R.string.journal_empty))
        save("new-1-opens")
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.PLAYED) }; settle(); save("new-2-played")
        // Nothing to edit, clear or save, and the layout all the same.
        press(Button.Y)
        assertTrue(ToolChange.inTool)
        rule.runOnUiThread { ToolChange.drop() }
    }

    @Test fun newPlayerEnglish() = newPlayer("en")
    @Test fun newPlayerArabic() = newPlayer("ar")

    /** One screen: every layout, on the days and in the day. */
    private fun single(tag: String, name: String, size: Pair<Int, Int>) {
        open(tag, one = true, size = size)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        fun shoot(what: String) {
            pastFades()
            val all = SettingsClarityShot.picture(rule.activity)
            Bitmap.createBitmap(all, 0, 0, size.first, size.second).let { c -> File(dir, "one-$name-$what-$tag.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            all.recycle()
        }
        for ((id, n) in listOf(io.github.zahakj.tandem.data.ToolPlans.MONTH to "month", io.github.zahakj.tandem.data.ToolPlans.DAY to "day", io.github.zahakj.tandem.data.ToolPlans.PLAYED to "played")) {
            rule.runOnUiThread { lay(id); JournalUi.goDay(day(19)) }; settle(2500); shoot(n)
            key(a); key(down)
            assertTrue(JournalUi.inDay)
            shoot("$n-in")
            rule.runOnUiThread { JournalUi.back() }; settle()
        }
        rule.runOnUiThread { lay(io.github.zahakj.tandem.data.ToolPlans.MONTH); JournalUi.changeLayout() }; settle(); key(down); shoot("change")
        rule.runOnUiThread { ToolChange.drop(); JournalUi.back() }; settle()
        assertFalse(JournalUi.open)
    }

    @Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi") @Test fun oneWide() = single("en", "16x9", 1920 to 1080)
    @Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi") @Test fun oneWideArabic() = single("ar", "16x9", 1920 to 1080)
    @Config(sdk = [34], qualifiers = "w1280dp-h960dp-land-mdpi") @Test fun oneSquare() = single("en", "4x3", 1280 to 960)
    @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-mdpi") @Test fun oneSmall() = single("en", "640", 640 to 480)
    @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-mdpi") @Test fun oneSmallArabic() = single("ar", "640", 640 to 480)

    /** A light look: every layout, on a day and in it, the Y menu, Change layout, and a game without a cover. */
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
    @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-mdpi") @Test fun aGamesMenuHidesNoButtons() {
        open("en", one = true, size = 640 to 480)
        rule.runOnUiThread { JournalUi.show(); JournalUi.goDay(day(19)) }; settle(3000)
        val foot = hasAnyAncestor(hasTestTag(LIFT_FOOT_TAG))
        fun said(own: Boolean) = listOf(R.string.common_choose, R.string.common_back).sumOf { rule.onAllNodes(hasText(Tx.s(it)) and (if (own) foot else !foot)).fetchSemanticsNodes().size }
        assertTrue(said(false) > 0)
        assertEquals(0, said(true))
        key(a); key(a); settle(1500)
        assertNotNull(Nav.menuFor)
        assertEquals(0, said(false))
        assertTrue(said(true) > 0)
        rule.runOnUiThread { Nav.closeMenus(); JournalUi.close() }; settle(2000)
    }

    private fun light(theme: String, tag: String, on: String = "two", size: Pair<Int, Int> = 1580 to 540) {
        open(tag, one = on != "two", size = size, theme = theme)
        unreadable("Lantern-Bay", Int.MAX_VALUE)
        fun shoot(what: String) {
            pastFades()
            val all = SettingsClarityShot.picture(rule.activity)
            Bitmap.createBitmap(all, 0, 0, size.first, size.second).let { c -> File(dir, "$theme-$on-$what-$tag.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            all.recycle()
        }
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue(waited { it === JournalCovers.None })
        for ((id, n) in listOf(io.github.zahakj.tandem.data.ToolPlans.MONTH to "month", io.github.zahakj.tandem.data.ToolPlans.DAY to "day", io.github.zahakj.tandem.data.ToolPlans.PLAYED to "played")) {
            rule.runOnUiThread { lay(id); JournalUi.goDay(day(if (n == "month") 22 else 19)) }; settle(2500)
            // The day's own pictures are read here for the first time.
            if (n == "day") repeat(4) { settle(200); Thread.sleep(100) }
            shoot(n)
            key(a); key(down); shoot("$n-in")
            rule.runOnUiThread { JournalUi.back() }; settle()
        }
        press(Button.Y); shoot("menu")
        rule.runOnUiThread { ToolMenu.close(); lay(io.github.zahakj.tandem.data.ToolPlans.MONTH); JournalUi.changeLayout() }; settle(); key(down); shoot("change")
        rule.runOnUiThread { ToolChange.drop(); JournalUi.close() }; settle()
    }
    /** What is chosen and the Y menu, the same in Play next, the Journal, Trophies and Stats: one shot of each per tool. */
    private fun same(name: String, tag: String, theme: String?, size: Pair<Int, Int>? = null) {
        open(tag, one = size != null, size = size ?: (1580 to 540), theme = theme)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        key(a); key(down); save("same-row-$name")
        press(Button.Y); save("same-menu-$name")
        rule.runOnUiThread { JournalUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }
    @Test fun sameDark() = same("dark", "en", null)
    @Test fun samePaper() = same("paper", "en", "paper")
    @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-mdpi") @Test fun sameSmall() = same("small", "fr", null, 640 to 480)
    @Test fun sameArabic() = same("dark", "ar", null)

    /** In a light look a game without a picture has a name to read, and a bar and a title stand out in their game's own hue. */
    private fun readable(look: String) {
        open("en", theme = look); settle(1000)
        assertFalse(Themes.live.dark)
        for (s in listOf("switch2", "ps2", "gc", "gba", "gamegear", "nds", "snes", "atari7800", "gb", "gbc", "xbox", "saturn", "unknown")) for (c in groundColors(s, Palette.Night)) assertTrue("a name on $s: ${Contrast.ratio(groundInk, c)}", Contrast.ratio(groundInk, c) >= Contrast.BODY)
        val card = Palette.Card.copy(alpha = 1f)
        fun hueOf(x: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(x.toArgb(), it) }[0]
        for (hue in 0 until 360 step 15) {
            val bright = tone(Color.hsv(hue.toFloat(), 0.6f, 0.8f))
            val c = inkOnPaper(bright, card)
            assertTrue("hue $hue", Contrast.ratio(c, card) >= Contrast.LARGE)
            val off = kotlin.math.abs(hueOf(bright) - hueOf(c))
            assertTrue("hue $hue stays its own, not ${hueOf(c)}", minOf(off, 360 - off) < 6f)
        }
    }
    @Test fun lightPaperReads() = readable("paper")
    @Test fun lightMistReads() = readable("mist")

    @Test fun lightPaper() = light("paper", "en")
    @Test fun lightPaperArabic() = light("paper", "ar")
    @Test fun lightMist() = light("mist", "en")
    @Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi") @Test fun lightPaperWide() = light("paper", "en", "16x9", 1920 to 1080)
    @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-mdpi") @Test fun lightPaperSmallArabic() = light("paper", "ar", "640", 640 to 480)

}
