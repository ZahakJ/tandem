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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlayNextPicks
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlayNextState
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.PlayNote
import io.github.zahakj.tandem.data.PlaySay
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.TimeToBeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Play next in the whole of Tandem, both screens side by side, over the made-up library: playnext/<what>-<language>.png.
 * On the way it checks what the buttons do, that another idea is drawn on the first frame after the press, and it
 * prints how long opening and turning took here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class PlayNextShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "playnext").apply { mkdirs() } }
    private lateinit var tag: String

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun game(title: String): Game = Libraries.games.first { it.title == title }
    private val day = 86_400_000L
    private val hour = 3600L

    /** What has been played, so every kind of idea has its proof. */
    private fun played() {
        val now = System.currentTimeMillis()
        val blank = Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, timeToBeat = null, firstSeen = now - 200 * day) } }
        Store.updateAll(blank)
        fun set(title: String, change: (GameMeta) -> GameMeta) = Store.update(game(title).key, change)
        set("Coral Quest") { it.copy(playSeconds = 5 * hour, playCount = 6, lastPlayed = now - 3 * day, timeToBeat = TimeToBeat(main = (7 * hour).toInt()), status = "playing") }
        set("Star Kite Racing") { it.copy(playSeconds = 4 * 22 * 60L, playCount = 4, lastPlayed = now - 8 * day) }
        set("Lantern Bay") { it.copy(playSeconds = 21 * hour, playCount = 9, lastPlayed = now - 40 * day, status = "finished", finishedAt = now - 40 * day, statusAt = now - 40 * day) }
        set("Night Bloom") { it.copy(developer = game("Lantern Bay").meta.developer) }
        set("Paper Lantern") { it.copy(timeToBeat = TimeToBeat(main = (2 * hour).toInt())) }
        set("Meadow Makers") { it.copy(firstSeen = now - 2 * day) }
        set("Tiny Tactics") { it.copy(playSeconds = 9 * hour, playCount = 5, lastPlayed = now - 20 * day, timeToBeat = TimeToBeat(main = (11 * hour).toInt())) }
    }

    private fun open(tag: String, one: Boolean = false) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves")) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        PlayNextStore.update { it.copy(notNow = emptyMap(), view = PlayNextState.ONE) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        PlayNextUi.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        played()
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

    private fun key(code: Int) = rule.runOnUiThread {
        PlayNextUi.onKey(code, true, 0); PlayNextUi.onKey(code, false, 0)
    }

    private fun pages(tag: String) {
        open(tag)
        val rtl = tag == "ar"
        val next = if (rtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT

        // Select opens it on the best idea, made before the page was asked for.
        var took = System.nanoTime()
        rule.runOnUiThread { Buttons.press(Button.Select) }
        rule.waitForIdle()
        rule.runOnUiThread { if (!PlayNextUi.open) PlayNextUi.show() }
        val showMs = (System.nanoTime() - took) / 1e6
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        val firstFrameMs = (System.nanoTime() - took) / 1e6
        assertTrue(PlayNextUi.showing)
        val first = PlayNextUi.game!!
        assertEquals("Coral Quest", first.title)
        rule.onNodeWithTag("playnext-title", useUnmergedTree = true).assertTextEquals(first.title)
        settle(); save("a-1-opens")
        val idea = PlayNextUi.idea!!
        assertEquals(PlayKind.Carry, idea.kind)
        assertEquals(listOf(PlaySay.Last(3), PlaySay.Left((2 * hour).toInt())), idea.says)

        // Another idea: there on the first frame after the press.
        took = System.nanoTime()
        key(next)
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        val nextMs = (System.nanoTime() - took) / 1e6
        val second = PlayNextUi.game!!
        assertNotEquals(first.key, second.key)
        rule.onNodeWithTag("playnext-title", useUnmergedTree = true).assertTextEquals(second.title)
        settle(); save("a-2-next")
        println("PlayNext[$tag] here: show ${"%.1f".format(showMs)} ms, first frame ${"%.1f".format(firstFrameMs)} ms, next idea's frame ${"%.1f".format(nextMs)} ms")

        // No lead reason twice in a row while another is left to go between, and never a finished game.
        val line = PlayNextUi.line!!
        val leads = line.ideas.ideas.map { it.lead!!::class }
        assertNotEquals(leads[0], leads[1])
        assertEquals("nothing is left to put apart", line.ideas.ideas, io.github.zahakj.tandem.data.PlayNext.apart(line.ideas.ideas))
        assertTrue(line.ideas.ideas.none { it.key == game("Lantern Bay").key })

        // Down to the choices: twenty minutes, proven by the game's own sittings.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(PlayNextUi.Spot(PlayNextUi.ROW_TIME, 0), PlayNextUi.spot)
        rule.runOnUiThread { PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, true, 0); PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, false, 0) }
        assertEquals(PlaySpan.Short, PlayNextUi.span)
        assertEquals("Star Kite Racing", PlayNextUi.game!!.title)
        assertTrue(PlayNextUi.idea!!.fits)
        settle(); save("a-3-chosen")

        // The same time again: the next idea for it, with the time still chosen.
        rule.runOnUiThread { PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, true, 0); PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, false, 0) }
        assertEquals(PlaySpan.Short, PlayNextUi.span)
        assertNotEquals("Star Kite Racing", PlayNextUi.game!!.title)

        // X clears the choices; B goes back up to the idea.
        rule.runOnUiThread { PlayNextUi.onButton(Button.X) }
        assertEquals(PlaySpan.Any, PlayNextUi.span)
        rule.runOnUiThread { PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_B, true, 0); PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_B, false, 0) }
        assertNull(PlayNextUi.spot)
        assertTrue(PlayNextUi.showing)

        // Not now: the game leaves the line and stays away.
        val gone = PlayNextUi.idea!!.key
        rule.runOnUiThread { PlayNextUi.onButton(Button.X) }
        assertTrue(PlayNextUi.line!!.ideas.ideas.none { it.key == gone })
        assertTrue(gone in PlayNextStore.state.notNow)
        assertTrue(PlayNextPicks.line().ideas.ideas.none { it.key == gone })

        // The strip goes round: R1 to the Journal and L1 back; L1 to Stats and R1 back. Each is the only one open, so B
        // in any of them leaves for where the places were opened from.
        rule.runOnUiThread { PlayNextUi.onButton(Button.R1) }; settle()
        assertTrue(JournalUi.showing)
        assertFalse(PlayNextUi.open)
        rule.runOnUiThread { JournalUi.onButton(Button.L1) }; settle()
        assertFalse(JournalUi.open)
        assertTrue(PlayNextUi.showing)
        rule.runOnUiThread { PlayNextUi.onButton(Button.L1) }; settle()
        assertTrue(StatsUi.showing)
        assertFalse(PlayNextUi.open)
        rule.runOnUiThread { StatsUi.onButton(Button.R1) }; settle()
        assertFalse(StatsUi.open)
        assertTrue(PlayNextUi.showing)

        // Y: three ideas at once, chosen while looking at the page. The same line, the same buttons.
        val lineBefore = PlayNextUi.line!!.ideas
        rule.runOnUiThread { PlayNextUi.onButton(Button.Y) }; settle(); save("y-ideas-at-once")
        rule.runOnUiThread { ChoicePicker.row!!.pick!!(PlayNextState.THREE); ChoicePicker.close() }; settle()
        assertTrue(PlayNextUi.three)
        assertEquals(lineBefore, PlayNextUi.line!!.ideas)
        save("b-1-opens")
        val shown = PlayNextUi.game!!
        took = System.nanoTime()
        key(next)
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        val nextThreeMs = (System.nanoTime() - took) / 1e6
        assertNotEquals(shown.key, PlayNextUi.game!!.key)
        rule.onNodeWithTag("playnext-title", useUnmergedTree = true).assertTextEquals(PlayNextUi.game!!.title)
        settle(); save("b-2-next")
        println("PlayNext[$tag] here, three at once: next idea's frame ${"%.1f".format(nextThreeMs)} ms")
        key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN); key(if (rtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        rule.runOnUiThread { PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, true, 0); PlayNextUi.onKey(KeyEvent.KEYCODE_BUTTON_A, false, 0) }
        assertEquals(PlayKind.Fresh, PlayNextUi.kind)
        assertTrue(PlayNextUi.line!!.ideas.ideas.all { it.kind == PlayKind.Fresh })
        settle(); save("b-3-chosen")
        rule.runOnUiThread { PlayNextUi.onButton(Button.X); PlayNextUi.back(); PlayNextStore.update { it.copy(view = PlayNextState.ONE) } }; settle()

        // Select again: the reel, landing on another of the ideas.
        val before = PlayNextUi.idea!!.key
        rule.runOnUiThread { PlayNextUi.onButton(Button.Select) }; settle(3000)
        assertNotEquals(before, PlayNextUi.idea!!.key)
        rule.runOnUiThread { SlotSpin.stop(); PlayNextUi.close() }; settle()

        // A library nobody has played yet: places to start, and said so.
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null) } })
        rule.runOnUiThread { PlayNextUi.show() }; settle(); save("a-4-nothing-played")
        assertEquals(PlayNote.NoHistory, PlayNextUi.line!!.ideas.note)
        rule.runOnUiThread { PlayNextUi.close() }; settle()

        // No games at all.
        val kept = Libraries.all
        Libraries.all = emptyList()
        rule.runOnUiThread { PlayNextUi.show() }; settle(); save("a-5-no-games")
        assertEquals(PlayNote.NoGames, PlayNextUi.line!!.ideas.note)
        rule.onNodeWithTag("playnext-note", useUnmergedTree = true).assertExists()
        rule.runOnUiThread { PlayNextUi.close() }
        Libraries.all = kept
        settle()
    }

    private fun single(tag: String) {
        open(tag, one = true)
        rule.runOnUiThread { PlayNextUi.show() }; settle(); save("one-1-opens")
        key(KeyEvent.KEYCODE_DPAD_DOWN); settle(); save("one-2-choices")
        rule.runOnUiThread { PlayNextUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }

    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")
    @Test fun oneScreenEnglish() = single("en")
    @Test fun oneScreenArabic() = single("ar")
}
