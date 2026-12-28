package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.saves.SaveCard
import io.github.zahakj.tandem.saves.SaveHold
import io.github.zahakj.tandem.saves.SaveLink
import io.github.zahakj.tandem.saves.SaveState
import io.github.zahakj.tandem.saves.SaveStatus
import io.github.zahakj.tandem.saves.TurnedOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * The save screens over a desk that answers from memory, in the whole of Tandem, in English and Arabic:
 * saves/<what>-<language>.png. Made-up devices, times and sizes. On the way it checks what each choice asks of the desk.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class SaveScreensShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "saves").apply { mkdirs() } }
    private lateinit var tag: String
    private lateinit var desk: FakeSaveDesk

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    /** The other screen is about [g], though the home beneath highlights another game. */
    private fun shows(g: Game, what: String) {
        assertEquals(what, g.key, (Selection.current as? Selected.GameItem)?.game?.key)
        // The home takes its highlight again (its focus is back after a menu closes): beneath, and never seen meanwhile.
        rule.runOnUiThread { Selection.current = Selected.GameItem(other) }; settle(400)
        assertEquals("$what, once the home highlights another", g.key, (Selection.current as? Selected.GameItem)?.game?.key)
    }
    private fun back(what: String) = assertEquals(what, other.key, (Selection.current as? Selected.GameItem)?.game?.key)
    private val other: Game get() = games.first { it.title == "Comet Courier" }

    private val games: List<Game> get() = Libraries.games
    private val day = 1_797_000_000_000L

    private fun open(tag: String) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves")) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        SaveUi.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        val ar = tag == "ar"
        desk = FakeSaveDesk(on = false, place = if (ar) "حاسوب غرفة الجلوس" else "Living room PC")
        desk.earlier = listOf(
            SaveCard("v3", if (ar) "ثور" else "Thor", day - 3_600_000L, 412_000),
            SaveCard("v2", if (ar) "الجهاز الصغير" else "Pocket", day - 90_000_000L, 398_000),
            SaveCard("v1", if (ar) "ثور" else "Thor", day - 400_000_000L, 371_000),
        )
        SaveUi.desk = desk
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private fun pages(tag: String) {
        open(tag)
        val ar = tag == "ar"
        val g = games[2]
        assertTrue("the home starts on another game", g.key != other.key)

        // No shared folder to keep saves in (no PC yet, or another kind of connection): said plainly, nothing to turn on.
        val without = FakeSaveDesk(on = false, place = null).also { it.setUp = null }
        rule.runOnUiThread { SaveUi.desk = without; SaveUi.openTurnOn() }; settle(); save("turn-on-no-folder")
        assertTrue("no Saves row is offered on games then", !SaveUi.offered)
        rule.runOnUiThread { SaveUi.close(); SaveUi.desk = desk }; settle()

        // Off by default: the page that turns saves on, and each way it can end.
        rule.runOnUiThread { SaveUi.openTurnOn() }; settle(); save("turn-on")
        desk.turns = TurnedOn.NoPc
        rule.runOnUiThread { SaveUi.turnOn() }; settle(); save("turn-on-no-pc")
        assertFalse(desk.on)
        desk.turns = TurnedOn.Existing
        rule.runOnUiThread { SaveUi.turnOn() }; settle(); save("turn-on-existing")
        assertFalse("saves already there are used only once the player says so", desk.on)
        rule.runOnUiThread { SaveUi.turnOn(join = true) }; settle()
        assertTrue(desk.on); assertNull(SaveUi.page)

        // The Saves row of a game's menu.
        desk.states[g.key] = SaveState(SaveStatus.UpToDate, day)
        rule.runOnUiThread { Selection.current = Selected.GameItem(g); Nav.openMenu(g) }; settle(); save("menu")
        rule.runOnUiThread { Nav.closeMenus(); SaveUi.open(g) }; settle(); shows(g, "the sheet"); save("sheet")
        assertEquals(SaveUi.Page.Sheet, SaveUi.page)
        desk.states[g.key] = SaveState(SaveStatus.Waiting, day); settle(); save("sheet-waiting")
        desk.states[g.key] = SaveState(SaveStatus.ThisDeviceOnly, day, why = if (ar) "فيها أكثر من لاعب واحد." else "It has more than one player in it."); settle(); save("sheet-this-device")
        rule.runOnUiThread { SaveUi.show(SaveUi.Page.Earlier) }; settle(); shows(g, "earlier saves"); save("earlier")
        rule.runOnUiThread { SaveUi.restore(desk.earlier[1]) }; settle(); shows(g, "the restore question"); save("restore")
        rule.runOnUiThread { Confirm.request = null; SaveUi.close() }; settle(); back("closed, the home's own highlight is back")
        assertTrue("nothing is restored without the answer", desk.calls.none { it.startsWith("restore") })

        // Both changed: the question, nothing chosen for the player.
        desk.states[g.key] = SaveState(
            SaveStatus.NeedsChoice, day - 86_400_000L,
            mine = SaveCard("mine", if (ar) "ثور" else "Thor", day - 1_800_000L, 412_000, "3F2A"),
            others = listOf(SaveCard("c7", if (ar) "الجهاز الصغير" else "Pocket", day - 7_200_000L, 405_500, "91BC")),
        )
        rule.runOnUiThread { SaveUi.open(g) }; settle(); shows(g, "the question"); save("question")
        // Two handhelds of one model, played a few minutes apart, then within the same minute; and one device's own two saves.
        val ask = desk.states[g.key]!!
        fun pair(mine: Long, other: Long, code: String = "91BC") = ask.copy(mine = SaveCard("mine", "AYN Thor", mine, 32_768, "3F2A"), others = listOf(SaveCard("c7", "AYN Thor", other, 32_768, code)))
        desk.states[g.key] = pair(day - 7_200_000L, day - 7_080_000L); settle(); save("question-same-name")
        desk.states[g.key] = pair(day, day + 21_000L); settle(); save("question-same-minute")
        desk.states[g.key] = pair(day, day - 90_000L, "3F2A"); settle(); save("question-own")
        desk.states[g.key] = ask; settle()
        assertEquals(SaveUi.Page.Question, SaveUi.page)
        assertEquals("the highlight starts on neither save", "later", FocusMemory.resolve(SaveUi.ROUTE, listOf("later", "mine", "other")))
        rule.runOnUiThread { SaveUi.close() }; settle()
        assertTrue("deciding later asks nothing of the desk", desk.calls.none { it.startsWith("choose") })
        rule.runOnUiThread { Selection.current = Selected.GameItem(g); Nav.openMenu(g) }; settle(); save("menu-needs-choice")
        // The mark is looked for where it would be met: on a game of the first shelf.
        val onShelf = games.firstOrNull { it.title == "Star Kite Racing" } ?: g
        desk.states[onShelf.key] = SaveState(SaveStatus.NeedsChoice)
        rule.runOnUiThread { Nav.closeMenus() }; settle(); save("home-mark")
        if (onShelf.key != g.key) desk.states.remove(onShelf.key)
        val full = desk.states[g.key]!!
        desk.states[g.key] = SaveState(SaveStatus.NeedsChoice)
        rule.runOnUiThread { SaveUi.open(g) }; settle(); shows(g, "the bare question"); save("question-bare")
        rule.runOnUiThread { SaveUi.back() }; settle(); shows(g, "back on the sheet")
        rule.runOnUiThread { SaveUi.back() }; settle(); back("out with B")
        rule.runOnUiThread { SaveUi.openTurnOn() }; settle(); assertNull("the page from Settings is about no game", Selection.about)
        rule.runOnUiThread { SaveUi.close() }; settle()
        desk.states[g.key] = full
        rule.runOnUiThread { SaveUi.open(g); SaveUi.choose("c7") }; settle()
        assertEquals("choose ${g.key} c7", desk.calls.last())
        rule.runOnUiThread { SaveUi.close() }; settle()
    }

    private fun press(code: Int) = rule.runOnUiThread {
        val now = android.os.SystemClock.uptimeMillis()
        for (a in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(android.view.KeyEvent(now, now, a, code, 0))
    }

    /** A game held for its newer save: how far it is, and what A and leaving Tandem do. */
    private fun hold(tag: String) {
        open(tag)
        val h = SaveHold().apply { progress = 0.34f }
        try {
            // Over the launch itself, which keeps every button to itself until then.
            val g = games[2]; val spec = g.platform.allPlayers.first()
            rule.runOnUiThread { LaunchFx.play(rule.activity, io.github.zahakj.tandem.Launcher.Plan(g, spec, null, null, false)) }; settle(100)
            assertTrue(LaunchFx.busy)
            rule.runOnUiThread { SaveLink.hold = h }; settle(400)
            Thread.sleep(400)
            save("wait")
            press(android.view.KeyEvent.KEYCODE_DPAD_CENTER); settle(300)
            assertEquals(SaveHold.Answer.Play, h.answer)
            rule.runOnUiThread { SaveLink.hold = null; LaunchFx.done(); LaunchFx.problem = null }; settle()
            val early = SaveHold(); early.answer(SaveHold.Answer.Play)
            assertNull("the press that started the game is no answer", early.answer)
            rule.runOnUiThread { SaveLink.hold = early }; settle(600)
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            assertEquals("no game opens over something else", SaveHold.Answer.Back, early.answer)
        } finally { SaveLink.hold = null }
    }

    /** A game whose save was left half moved: what helps, and starting all the same only after hearing what that means. */
    private fun half(tag: String) {
        open(tag)
        val g = games[2]; val plan = io.github.zahakj.tandem.Launcher.Plan(g, g.platform.allPlayers.first(), null, null, false)
        fun now() = LaunchFx.problem as? io.github.zahakj.tandem.LaunchProblem.HalfSave
        val ok = android.view.KeyEvent.KEYCODE_DPAD_CENTER
        // The answers stand one under the other.
        val next = android.view.KeyEvent.KEYCODE_DPAD_DOWN
        try {
            for (access in listOf(false, true)) {
                rule.runOnUiThread { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.HalfSave(g, plan, access) }; settle()
                save(if (access) "half-access" else "half-stuck")
                if (!access) { rule.runOnUiThread { LaunchFx.problem = null }; settle() }
            }
            press(next); settle(400); press(ok); settle()
            assertEquals("no game starts before the second question", null, LaunchFx.playing)
            assertTrue("told first: ${LaunchFx.problem}, at ${Nav.route}", now()?.sure == true); assertFalse(LaunchFx.busy); save("half-sure")
            // The same button again is "not now": nothing starts by pressing on.
            press(ok); settle(); assertNull(LaunchFx.problem); assertFalse(LaunchFx.busy)
            rule.runOnUiThread { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.HalfSave(g, plan, true, sure = true) }; settle()
            press(next); settle(400); press(ok); settle(100)
            assertTrue("started, knowing it", LaunchFx.playing!!.plan.halfSave)
            // Asked again another day: the highlight is not on "Start anyway" because it was pressed last time.
            rule.runOnUiThread { LaunchFx.done() }; settle()
            rule.runOnUiThread { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.HalfSave(g, plan, true, sure = true) }; settle()
            press(ok); settle(); assertNull(LaunchFx.problem); assertFalse(LaunchFx.busy)
            rule.runOnUiThread { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.HalfSave(g, plan, true) }; settle()
            save("half-again"); assertTrue("still that question: ${LaunchFx.problem}", now()?.access == true)
            // The system clock here stands near nought, which Nav takes for a double press.
            Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, -1000)
            press(ok); settle(2000)
            assertNull(LaunchFx.problem); assertEquals("the row that helps, at ${Nav.route}", "play", SettingsCategories.idOf(Nav.route)); assertEquals("Playing/Device access", FocusMemory.get(Nav.route.key)); save("half-row")
        } finally { rule.runOnUiThread { LaunchFx.done(); LaunchFx.problem = null; while (Nav.back()) Unit } }
    }

    @Test fun halfEnglish() = half("en")
    @Test fun halfArabic() = half("ar")
    @Test fun halfFrench() = half("fr")
    @Test fun halfJapanese() = half("ja")
    @Test fun halfSpanish() = half("es")
    @Test fun halfPortuguese() = half("pt-BR")
    @Test fun halfChinese() = half("zh-CN")
    @Test fun holdEnglish() = hold("en")
    @Test fun holdArabic() = hold("ar")
    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")
}
