package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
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
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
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

    private fun save(name: String) {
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
        HomeStore.editSessions { sessions }
        val comet = sessions.first { it.k == game("Comet Courier").key }
        ExtrasStore.updateNotes { it.copy(sessions = mapOf("${comet.k}@${comet.s}" to "Found the east lighthouse at last."), games = mapOf(game("Coral Quest").key to "The reef is the best part.")) }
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

    private fun open(tag: String, one: Boolean = false, fresh: Boolean = false) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves")) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close()
        PlayNextUi.close(); TrophiesUi.close(); TrophyMore.close(); JournalUi.close()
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
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (if (one) 1580 else 960).toDp() }).fillMaxHeight().clipToBounds()) {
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

    private fun pages(tag: String) {
        open(tag)
        val next = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val before = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT

        // It opens on the latest day played: its date, what it held, its note, and what happened in order.
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertTrue(JournalUi.showing)
        assertEquals(day(22), JournalUi.day)
        rule.onNodeWithTag("journal-title").assertTextEquals(JournalText.weekday(day(22)))
        rule.onNodeWithTag("journal-kicker").assertTextEquals(JournalText.date(day(22)))
        val line = Tx.p(R.plurals.journal_day_line, 2, formatPlayLong(70 * 60L), 2)
        // 1 h 10 min on the Tuesday, 45 min on the Monday, nothing since: the longest of the week so far.
        rule.onNodeWithTag("journal-line").assertTextEquals(line + " " + Tx.s(R.string.journal_day_longest))
        rule.onAllNodesWithTag("journal-note")[0].assertExists()
        assertEquals(2, rule.onAllNodesWithTag("journal-session").fetchSemanticsNodes().size)
        save("j-1-opens")

        // A day on is the 23rd, with nothing played; another is today, and there the calendar ends.
        key(next)
        assertEquals(day(23), JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_day_none))
        save("j-2-nothing")
        key(next); key(next)
        assertEquals("no day after today", today, JournalUi.day)

        // A week up, then on: the Saturday, three games, two pictures and a trophy. Last week's, so no word of this week.
        key(up)
        assertEquals(day(17), JournalUi.day)
        key(next); key(next)
        assertEquals(day(19), JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.p(R.plurals.journal_day_line, 3, formatPlayLong(125 * 60L), 3))
        save("j-3-step")

        // A goes into the day: its sessions, each with A for a note.
        key(a)
        assertEquals(JournalUi.ROW_DAY, JournalUi.row)
        assertEquals(game("Coral Quest").key, JournalUi.session?.k)
        key(next)
        assertEquals(game("Tiny Tactics").key, JournalUi.session?.k)
        key(down)
        assertEquals(game("Drift Island").key, JournalUi.session?.k)
        save("j-4-in-the-day")
        key(a)
        assertNotNull("A writes the session's note", TextEntry.request)
        rule.runOnUiThread { TextEntry.request!!.onDone("Rowed out at night."); TextEntry.request = null }; settle()
        val drift = JournalUi.session!!
        assertEquals("Rowed out at night.", ExtrasStore.notes.sessions["${drift.k}@${drift.s}"])
        assertEquals(2, JournalData.noted.size)

        // Y: the session's editing, the game's note and rating, the CSV files and clearing, in one menu.
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        val menu = ChoicePicker.row
        assertNotNull(menu)
        save("j-5-more")
        rule.runOnUiThread { menu!!.pick!!("edit"); ChoicePicker.close() }; settle()
        assertEquals(drift, PlaySessions.menuFor)
        save("j-6-edit")
        // Its length changed there shows on the page at once.
        rule.runOnUiThread { PlaySessions.close(); PlaySessions.setLength(drift, 50 * 60L) }; settle()
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.p(R.plurals.journal_day_line, 3, formatPlayLong(155 * 60L), 3))
        // The game's note.
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ChoicePicker.row!!.pick!!("game"); ChoicePicker.close() }; settle()
        assertNotNull(TextEntry.request)
        rule.runOnUiThread { TextEntry.request!!.onDone("An island that moves."); TextEntry.request = null }; settle()
        assertEquals("An island that moves.", ExtrasStore.notes.games[game("Drift Island").key])
        // B steps out of the day, on its press.
        val b = KeyEvent.KEYCODE_BUTTON_B
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertEquals(JournalUi.ROW_MAIN, JournalUi.row)
        assertTrue(JournalUi.open)

        // The games, the most played first, each with its note or its sessions.
        repeat(3) { key(up) }
        assertEquals(JournalUi.ROW_VIEW, JournalUi.row)
        key(next)
        assertEquals(JournalUi.View.Games, JournalUi.view)
        key(down)
        assertEquals(game("Coral Quest").key, JournalUi.gameKey)
        rule.onNodeWithTag("journal-title").assertTextEquals("Coral Quest")
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_game_total, formatPlayLong((4 * 45 + 70) * 60L)))
        save("j-7-games")

        // The notes, the newest first.
        key(up); key(next)
        assertEquals(JournalUi.View.Notes, JournalUi.view)
        key(down)
        assertEquals(listOf(game("Comet Courier").key, game("Drift Island").key), JournalData.noted.map { it.k })
        rule.onNodeWithTag("journal-title").assertTextEquals("Comet Courier")
        save("j-8-notes")

        // A panel that showed a session leads to its day.
        rule.runOnUiThread { JournalUi.want(at(11, 20, 0)) }; settle()
        assertEquals(JournalUi.View.Days, JournalUi.view)
        assertEquals(day(11), JournalUi.day)

        // The strip: Trophies one way, Play next the other, and back here.
        rule.runOnUiThread { JournalUi.onButton(Button.R1) }; settle()
        assertTrue(TrophiesUi.showing && !JournalUi.open)
        rule.runOnUiThread { TrophiesUi.onButton(Button.L1) }; settle()
        assertTrue(JournalUi.showing && !TrophiesUi.open)

        // Clearing asks first, and then the Journal says there is nothing, kindly.
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ChoicePicker.row!!.pick!!("clear"); ChoicePicker.close() }; settle()
        assertNotNull("clearing is held for", Confirm.request)
        assertTrue(HomeStore.sessions.isNotEmpty())
        rule.runOnUiThread { Confirm.request = null; PlaySessions.clear(HomeStore.sessions) }; settle(2000)
        assertTrue(JournalData.days.isEmpty() && JournalData.noted.isEmpty())
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_day_none))

        // B leaves on its press; the rest of that press goes nowhere. A held Y finds no tile to pick up.
        assertFalse("the page has Y to itself", gridCanGrab())
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(JournalUi.onKey(b, true, 0), !JournalUi.open, JournalUi.onKey(b, true, 1), JournalUi.onKey(b, false, 0), !JournalUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
    }

    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")

    private fun newPlayer(tag: String) {
        open(tag, fresh = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        assertEquals(today, JournalUi.day)
        rule.onNodeWithTag("journal-line").assertTextEquals(Tx.s(R.string.journal_day_none))
        assertNull(JournalUi.session)
        save("new-1-opens")
        rule.runOnUiThread { JournalUi.pickView(JournalUi.View.Notes) }; settle()
        rule.onNodeWithTag("journal-none").assertTextEquals(Tx.s(R.string.journal_none_notes))
        save("new-2-notes")
        // Nothing to edit, clear or save: Y says so.
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        assertNull(ChoicePicker.row)
    }

    @Test fun newPlayerEnglish() = newPlayer("en")
    @Test fun newPlayerArabic() = newPlayer("ar")

    @Test fun oneScreen() {
        open("en", one = true)
        rule.runOnUiThread { JournalUi.show() }; settle(3000)
        save("one-1-opens")
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("the days step on the page itself", day(21), JournalUi.day)
        key(down)
        assertTrue(JournalUi.deck)
        save("one-2-month")
        key(KeyEvent.KEYCODE_DPAD_RIGHT); key(a)
        assertEquals(JournalUi.ROW_DAY, JournalUi.row)
        save("one-3-in-the-day")
        rule.runOnUiThread { JournalUi.back() }; settle()
        rule.runOnUiThread { JournalUi.back() }; settle()
        assertTrue(JournalUi.open && !JournalUi.deck)
        rule.runOnUiThread { JournalUi.back() }; settle()
        assertFalse(JournalUi.open)
    }
}
