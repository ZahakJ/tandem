package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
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
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.ShelfTab
import io.github.zahakj.tandem.data.ShelvesBy
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolLook
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.TrophiesUi.Zone
import kotlinx.coroutines.launch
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
 * Trophies in the whole of Tandem, over the made-up library with made-up trophies and badges: on two screens at the
 * size of the real ones, and on one at 16:9, 4:3 and 640x480. trophies/<what>-<language>.png. On the way it checks
 * what the buttons and a finger do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3180dp-h1100dp-land-mdpi")
class TrophiesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "trophies").apply { mkdirs() } }
    private lateinit var tag: String

    /** One screen in dp and its density; null: the two of a dual-screen handheld. */
    private class One(val w: Int, val h: Int, val font: Float = 1f)
    private var one: One? = null

    private fun settle(ms: Int = 1200) {
        repeat(ms / 100) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(10) }
    }

    private fun save(name: String) {
        val all = SettingsClarityShot.picture(rule.activity)
        val b = one.let { if (it == null) Bitmap.createBitmap(all, 0, 0, 1920 + 20 + 1240, 1080) else Bitmap.createBitmap(all, 0, 0, it.w * 2, it.h * 2) }
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle(); all.recycle()
    }

    /** The guide's two pictures of the page (scripts/pictures.json): each screen on its own. */
    private fun guide() {
        val all = SettingsClarityShot.picture(rule.activity)
        val out = File(dir, "guide").apply { mkdirs() }
        for ((part, x, w) in listOf(Triple("top", 0, 1920), Triple("bottom", 1940, 1240))) {
            val b = Bitmap.createBitmap(all, x, 0, w, 1080)
            File(out, "trophies-$part.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            b.recycle()
        }
        all.recycle()
    }

    private val now = System.currentTimeMillis()
    private val day = 86_400_000L
    private fun game(title: String): Game = Libraries.games.first { it.title == title }

    private fun set(title: String, earned: Int, total: Int, from: FeatFrom = FeatFrom.Retro, badges: Boolean = true): List<Feat> =
        MadeTrophies.set(ApplicationProvider.getApplicationContext(), game(title), earned, total, from, badges, now)

    private fun usual() {
        TrophyFeats.extra = set("Coral Quest", 12, 30) + set("Lantern Bay", 9, 15) + set("Sky Relay", 16, 18) + set("Echo Shrine", 4, 24, FeatFrom.Steam) + set("Glass Garden", 8, 8) + set("Star Kite Racing", 0, 31, badges = false)
        val order = listOf("Coral Quest", "Lantern Bay", "Sky Relay", "Echo Shrine", "Glass Garden", "Star Kite Racing")
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(lastPlayed = order.indexOf(g.title).let { if (it < 0) 0 else now - it * day - 3_600_000L }) } })
    }

    /** Sixty games of one to eighty trophies each, some done and some not begun. */
    private fun many() {
        val base = Libraries.all.orEmpty()
        Libraries.all = base.map { l -> PlatformLibrary(l.platform, l.games + (2..4).flatMap { n -> l.games.map { g -> Game(g.platform, File(g.file.parentFile, "${g.title} $n.bin"), "${g.title} $n", null) } }, l.art) }
        Store.updateAll(Libraries.games.filter { it.title.last().isDigit() }.associate { g -> g.key to { m: GameMeta -> game(g.title.dropLast(2)).meta.let { of -> m.copy(box = of.box, hero = of.hero) } } })
        TrophyFeats.extra = Libraries.games.take(60).flatMapIndexed { i, g -> val total = 1 + i * 37 % 80; set(g.title, when (i % 5) { 0 -> total; 1 -> 0; else -> total * (i % 7) / 7 }, total, if (i % 3 == 0) FeatFrom.Steam else FeatFrom.Retro) }
    }

    private fun open(tag: String, one: One? = null, theme: String? = null, fill: () -> Unit = ::usual) {
        this.tag = tag; this.one = one
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves", theme = theme ?: it.look.theme)) }
        SystemPrefs.update { it.copy(singleScreen = one != null) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        Places.closeAll(); TrophyMore.close()
        TrophyChoices.layout = TrophyLayout.Cabinet; TrophyChoices.by = ShelvesBy.Played; TrophyChoices.goals = false; TrophyChoices.secrets = false; TrophyChoices.source = null
        ExtrasStore.updateTrophies { it.copy(unlocked = mapOf("hour" to now - 80 * day, "ten-hours" to now - 60 * day)) }
        TrophyFeats.extra = emptyList(); TrophyMore.extraRecent = emptyList()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        fill()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    if (one != null) Screen(one.w * 2, one.h * 2, 2f, one.font) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } } }
                    else {
                        Screen(1920, 1080, 369f / 160f, 1f) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } } }
                        Box(Modifier.size(20.toDpHere()))
                        Screen(1240, 1080, 369f / 160f, 1f) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                    }
                }
            }
        }
        settle(2500)
        rule.runOnUiThread { TrophiesUi.show() }; settle(3500)
        assertTrue(TrophiesUi.showing)
    }

    @androidx.compose.runtime.Composable
    private fun Int.toDpHere() = with(LocalDensity.current) { toDp() }

    @androidx.compose.runtime.Composable
    private fun Screen(w: Int, h: Int, density: Float, font: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
        Box(Modifier.size(w.toDpHere(), h.toDpHere()).clipToBounds()) { CompositionLocalProvider(LocalDensity provides Density(density, font)) { content() } }
    }

    /** The words of every [tag] in view: the shelves kept ready beside it have the same ones, and stand nowhere. */
    private fun names(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { n -> val t = androidx.compose.ui.semantics.SemanticsProperties.Text; (if (t in n.config) n else n.children.first()).config[t].joinToString("") { it.text } }

    private fun key(code: Int) { rule.runOnUiThread { TrophiesUi.onKey(code, true, 0); TrophiesUi.onKey(code, false, 0) }; settle(500) }
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val next get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
    private val prev get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
    /** The words at [tag], also where they get smaller to fit and stand a level below it. */
    private fun said(tag: String): String {
        val t = androidx.compose.ui.semantics.SemanticsProperties.Text
        val n = rule.onNodeWithTag(tag).fetchSemanticsNode()
        return (if (t in n.config) n else n.children.first()).config[t].joinToString("") { it.text }
    }
    private fun button(which: Button) { rule.runOnUiThread { TrophiesUi.onButton(which) }; settle(700) }

    /** Through the cabinet by buttons, two screens. */
    private fun through(tag: String) {
        open(tag)
        val coral = game("Coral Quest").key
        assertEquals("the game last played leads", coral, TrophiesUi.shelf?.game)
        assertEquals("Coral Quest", said("trophies-game"))
        val first = TrophiesUi.feat!!
        assertFalse("it opens on what comes next", first.earned)
        assertTrue("a trophy shows once: the row within reach has other games'", TrophiesUi.reach.none { it.game == coral })
        assertEquals(listOf(first.title), names("trophies-title"))
        save("c-1-opens"); if (tag == "en") guide()
        key(prev)
        assertTrue(TrophiesUi.feat!!.earned)
        assertEquals("the list goes along", ShelfTab.Earned, TrophiesUi.tab)
        assertEquals(listOf(TrophiesUi.feat!!.title), names("trophies-picked-title"))
        save("c-2-earned")
        key(down)
        assertEquals(game("Lantern Bay").key, TrophiesUi.shelf?.game)
        key(up)
        assertEquals("a shelf is as it was left", 11, TrophiesUi.cursor(TrophiesUi.shelf!!))
        key(up)
        assertEquals(Zone.Reach, TrophiesUi.zone)
        save("c-3-reach")
        val near = TrophiesUi.feat!!
        key(a)
        assertEquals(near.key, TrophiesUi.feat?.key)
        assertEquals(near.game, TrophiesUi.shelf?.game)
        key(a)
        assertEquals(Zone.List, TrophiesUi.zone)
        key(down)
        save("c-4-list")
        // The tabs: what can be missed is what the source says, and nothing else.
        while (TrophiesUi.shelf?.game != coral) { key(b); rule.runOnUiThread { TrophiesUi.pickShelf(TrophiesUi.data.shelves.first()) }; settle(300) }
        while (TrophiesUi.tab != ShelfTab.Missable) button(if (TrophiesUi.tab == ShelfTab.Earned) Button.L1 else Button.R1)
        assertTrue(TrophiesUi.list.isNotEmpty() && TrophiesUi.list.all { it.missable && !it.earned })
        save("c-5-missable")
        // Y: one menu; the accounts in the list's place, where Tandem's own goals are turned on.
        button(Button.Y)
        assertTrue(ToolMenu.isOf(TrophiesUi.MENU))
        save("c-6-menu")
        rule.runOnUiThread { ToolMenu.close(); TrophiesUi.more() }; settle(1500)
        assertTrue(TrophyMore.open)
        assertTrue(TrophyFeats.all.none { it.from == FeatFrom.Tandem })
        key(down)
        save("c-7-accounts")
        key(b)
        assertFalse(TrophyMore.open)
        // Change layout: tried on the page itself; Tandem's goals are turned on there, and what was earned is still earned.
        rule.runOnUiThread { TrophiesUi.changeLayout() }; settle(1500)
        save("l-1-change")
        key(next); assertEquals(TrophyLayout.Closest, TrophyChoices.layout); settle(1500); save("l-2-closest")
        key(next); assertEquals(TrophyLayout.Latest, TrophyChoices.layout); settle(1500); save("l-3-latest")
        key(prev); key(prev)
        key(down); key(next); assertEquals(ShelvesBy.Earned, TrophyChoices.by)
        key(down); key(prev); settle(1500)
        assertTrue(TrophyChoices.goals)
        button(Button.X)
        key(b)
        assertFalse(ToolChange.inTool)
        assertEquals("earned before, and still", 2, TrophyFeats.all.count { it.from == FeatFrom.Tandem && it.earnedAt > 0 })
        rule.runOnUiThread { TrophyChoices.by = ShelvesBy.Played }; settle()
        rule.runOnUiThread { TrophiesUi.pickShelf(TrophiesUi.data.shelves.last()) }; settle()
        assertNull(TrophiesUi.shelf?.game)
        save("c-8-goals")
        // B goes back on its press; the rest of that press goes nowhere.
        while (TrophiesUi.zone == Zone.List) key(b)
        assertFalse("the page has Y to itself", gridCanGrab())
        // Days and back: the Journal in its place, then this page as it was left.
        rule.runOnUiThread { TrophiesUi.pickShelf(TrophiesUi.data.shelves.first()) }; settle(300)
        val stood = TrophiesUi.feat?.key
        button(Button.Y)
        rule.runOnUiThread { ToolMenu.pick("days") }; settle()
        assertTrue("the Journal is in front", JournalUi.showing && !TrophiesUi.showing)
        rule.runOnUiThread { JournalUi.close() }; settle()
        assertTrue("back on the trophies", TrophiesUi.showing)
        assertEquals("on the one left", stood, TrophiesUi.feat?.key)
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(TrophiesUi.onKey(b, true, 0), !TrophiesUi.open, TrophiesUi.onKey(b, true, 1), TrophiesUi.onKey(b, false, 0), !TrophiesUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
        // Home, and another screen opening, put it away.
        rule.runOnUiThread { TrophiesUi.show(); Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { TrophiesUi.show(); Nav.goNow(Route.Widgets) }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { while (Nav.back()) Unit }; settle()
        // Make it yours has it on Tools, the page itself over the home.
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Tools); Studio.pickTool(ToolPlans.Trophies) }; settle(2500)
        rule.onNodeWithTag("trophies").assertExists()
        save("l-4-make-it-yours")
        rule.runOnUiThread { Studio.pickTool(ToolPlans.PlayNext); Studio.close() }; settle()
    }

    @Test fun english() = through("en")
    @Test fun arabic() = through("ar")

    private fun close() { rule.runOnUiThread { TrophiesUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle(300) }

    /** Closest and Latest, on two screens and on one. */
    private fun others(name: String, tag: String, one: One?, theme: String? = null) {
        open(tag, one, theme)
        rule.runOnUiThread { TrophyChoices.layout = TrophyLayout.Closest }; settle(1500)
        assertTrue(TrophiesUi.feat!!.let { !it.earned })
        save("$name-closest-1")
        val was = TrophiesUi.feat
        key(down)
        assertTrue(TrophiesUi.feat != was)
        save("$name-closest-2")
        key(a); assertEquals(Zone.List, TrophiesUi.zone); save("$name-closest-3-list"); key(b)
        rule.runOnUiThread { TrophyChoices.layout = TrophyLayout.Latest }; settle(1500)
        save("$name-latest-1")
        key(next); key(next); settle()
        assertEquals(2, TrophiesUi.lineAt)
        save("$name-latest-2")
        close()
    }

    @Test fun otherLayouts() = others("two", "en", null)
    @Test fun otherLayoutsArabic() = others("two", "ar", null)
    @Test fun otherLayoutsWide() = others("one-169", "en", One(854, 480))
    @Test fun otherLayoutsSquare() = others("one-43", "en", One(640, 480))

    @Test fun sixtyGames() {
        open("en", fill = ::many)
        assertEquals(60, TrophiesUi.data.games)
        save("many-1")
        repeat(30) { rule.runOnUiThread { TrophiesUi.shelfStep(1) } }; settle()
        save("many-2-middle")
        repeat(60) { rule.runOnUiThread { TrophiesUi.shelfStep(1) } }; settle()
        assertEquals(TrophiesUi.data.shelves.size - 1, TrophiesUi.shelfAt)
        save("many-3-end")
        close()
    }

    /** Everywhere, or one source: from the Y menu, kept, said in the page's head, and never in the way of a trophy asked for. */
    @Test fun oneSource() = sources("en")
    @Test fun oneSourceArabic() = sources("ar")

    /** Both menus on the smallest screen: every name whole. */
    @Test fun menusSmall() {
        open("en", One(640, 480))
        button(Button.Y); save("s-5-menu-small")
        pick("source"); save("s-6-sources-small")
        rule.runOnUiThread { ToolMenu.close() }; settle(300)
        close()
    }

    /** A menu put away is off the page, not a card nobody sees that takes the taps; it comes back with the next Y. */
    @Test fun menuGone() {
        open("en", One(640, 480))
        repeat(2) {
            button(Button.Y); rule.onNodeWithTag("trophies-menu").assertExists()
            rule.runOnUiThread { ToolMenu.close() }; settle(900)
            rule.onNodeWithTag("trophies-menu").assertDoesNotExist()
        }
        close()
    }

    private fun pick(id: String) { rule.runOnUiThread { ToolMenu.pick(id) }; settle(900) }

    private fun sources(tag: String) {
        open(tag)
        val steam = game("Echo Shrine").key
        assertEquals(listOf(FeatFrom.Retro, FeatFrom.Steam), TrophyFeats.sources.sortedBy { it.name })
        // The same gathered again leaves the page's shelves as they are.
        val stood = TrophyFeats.cabinet
        val again = Thread { kotlinx.coroutines.runBlocking { TrophyFeats.load() } }.apply { start() }
        settle(1500); again.join(5000)
        assertFalse("it was gathered", again.isAlive)
        assertTrue("nothing new, nothing made anew", stood === TrophyFeats.cabinet)
        button(Button.Y); save("s-1-menu")
        pick("source")
        assertEquals("source", ToolMenu.choosing)
        assertEquals("on the one chosen now", 1, ToolMenu.at)
        save("s-2-sources")
        pick("ch:${1 + TrophyFeats.sources.indexOf(FeatFrom.Steam)}")
        assertEquals(listOf(steam), TrophiesUi.data.shelves.map { it.game })
        assertTrue(said("trophies-count").endsWith("Steam"))
        save("s-3-steam")
        close(); rule.runOnUiThread { TrophiesUi.show() }; settle(1500)
        assertEquals("it is remembered", listOf(steam), TrophiesUi.data.shelves.map { it.game })
        // A trophy from elsewhere is asked for: it shows, and the next opening is as chosen.
        close()
        val coral = TrophyFeats.all.first { it.game == game("Coral Quest").key }
        rule.runOnUiThread { TrophiesUi.want(coral.key); TrophiesUi.show() }; settle(2000)
        assertEquals(coral.key, TrophiesUi.feat?.key)
        close(); rule.runOnUiThread { TrophiesUi.show() }; settle(1500)
        assertEquals(FeatFrom.Steam, TrophyFeats.source)
        rule.runOnUiThread { TrophiesUi.keepTo(null) }; settle(900)
        // The finished games, in Stats: B comes back to the trophy left.
        rule.runOnUiThread { Store.update(game("Glass Garden").key) { it.copy(status = "finished", finishedAt = now) }; TrophiesUi.pickShelf(TrophiesUi.data.shelves[1]) }; settle(900)
        val left = TrophiesUi.feat?.key
        button(Button.Y); pick("finished")
        assertTrue(StatsUi.showing && !TrophiesUi.showing)
        assertEquals(StatsUi.Step.Status("finished"), StatsUi.step)
        save("s-4-finished")
        rule.runOnUiThread { StatsUi.back() }; settle()
        assertTrue(TrophiesUi.showing && !StatsUi.open)
        assertEquals(left, TrophiesUi.feat?.key)
        // One source alone: nothing to choose.
        rule.runOnUiThread { TrophyFeats.extra = set("Coral Quest", 3, 9); TrophyChoices.by = ShelvesBy.Earned }; settle(900)
        button(Button.Y)
        assertTrue(ToolMenu.rows.none { it.id == "source" })
        rule.runOnUiThread { ToolMenu.close() }; settle(300)
        close()
    }

    /** Closest: a game whose picture can't be read doesn't keep the art of the one before behind its trophy. */
    @Test fun brokenArt() {
        open("en")
        rule.runOnUiThread { TrophyChoices.layout = TrophyLayout.Closest }; settle(2500)
        save("broken-1-before")
        val on = TrophiesUi.line[1].game!!
        val bad = File(dir, "broken.jpg").apply { writeBytes(ByteArray(2000) { 7 }) }
        rule.runOnUiThread { Store.update(on) { it.copy(hero = bad.path, box = bad.path) } }; settle(600)
        key(down); settle(3000)
        assertEquals(on, TrophiesUi.game?.key)
        save("broken-2-after")
        close()
    }

    @Test fun twoHundredInOne() {
        open("en") { TrophyFeats.extra = set("Coral Quest", 90, 200) }
        save("long-1")
        repeat(60) { rule.runOnUiThread { TrophiesUi.step(1) } }; settle()
        save("long-2")
        repeat(200) { rule.runOnUiThread { TrophiesUi.step(1) } }; settle()
        assertEquals(199, TrophiesUi.cursor(TrophiesUi.shelf!!))
        save("long-3-end")
        close()
    }

    @Test fun theFewCases() {
        open("en") { TrophyFeats.extra = set("Coral Quest", 0, 1) }; save("few-1-one"); close()
        rule.runOnUiThread { TrophyFeats.extra = set("Coral Quest", 20, 20) + set("Sky Relay", 9, 9); TrophiesUi.show(); TrophyChoices.by = ShelvesBy.Earned }; settle(2500); save("few-2-all-earned"); close()
        rule.runOnUiThread { TrophyFeats.extra = set("Coral Quest", 0, 24) + set("Sky Relay", 0, 9); TrophiesUi.show(); TrophyChoices.by = ShelvesBy.Played }; settle(2500); save("few-3-none-earned"); close()
        rule.runOnUiThread { TrophyFeats.extra = emptyList(); TrophiesUi.show(); TrophyChoices.by = ShelvesBy.Nearest }; settle(2500)
        rule.onNodeWithTag("trophies-none").assertTextEquals(Tx.s(R.string.trophies_sign_in))
        assertTrue("where to sign in is right there", TrophyMore.open)
        save("few-4-no-account"); close()
    }

    @Test fun noAccountOneScreen() {
        open("en", One(640, 480)) { }; save("one-43-no-account"); close()
    }

    /** All of the cabinet changes in the frame of the press: no game stands on two shelves while it does. */
    @Test fun oneFrameForAllShelves() {
        open("en") { many() }
        repeat(4) { i ->
            rule.runOnUiThread { TrophiesUi.onKey(if (i == 3) up else down, true, 0); TrophiesUi.onKey(if (i == 3) up else down, false, 0) }
            repeat(4) {
                Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val all = names("trophies-game") + names("trophies-other")
                assertEquals("the one in view and two others: $all", 3, all.size)
                assertEquals("each once: $all", all.size, all.toSet().size)
            }
            settle(300)
        }
        close()
    }

    /** With no account Tandem's own are there from the first day; turned off, the page says what to connect. */
    @Test fun tandemsOwnFromTheFirstDay() {
        assertEquals("on unless turned off", ToolChoice.ON, ToolLook().value(ToolPlans.Trophies, ToolPlans.GOALS))
        open("en") { TrophyChoices.goals = true }
        assertEquals(2, TrophyFeats.all.count { it.from == FeatFrom.Tandem && it.earnedAt > 0 })
        assertFalse("the shelf leads, not the accounts", TrophyMore.open)
        save("few-5-tandems-own")
        // Alone on the page: up and down go from row to row, and nothing here can be missed.
        assertFalse(ShelfTab.Missable in TrophiesUi.shelf!!.tabs)
        val s = TrophiesUi.shelf!!
        val from = TrophiesUi.cursor(s)
        assertTrue(TrophiesUi.across > 1)
        key(down); assertEquals(from + TrophiesUi.across, TrophiesUi.cursor(s))
        repeat(6) { key(down) }; assertEquals("in the last row, in the same place along it", (s.total - 1) / TrophiesUi.across to from % TrophiesUi.across, TrophiesUi.cursor(s).let { it / TrophiesUi.across to it % TrophiesUi.across })
        repeat(6) { key(up) }; assertTrue(TrophiesUi.cursor(s) < TrophiesUi.across)
        rule.runOnUiThread { TrophiesUi.close(); TrophiesUi.show() }; settle()
        // The first games come in: the page is on its first shelf still, until somebody goes to another.
        fun comes(title: String) { TrophyFeats.extra += set(title, 2, 9, FeatFrom.Retro); kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { TrophyFeats.load() }; settle() }
        comes("Coral Quest")
        assertEquals(2, TrophyFeats.cabinet.shelves.size)
        assertEquals("a game leads, Tandem's own come last", 0, TrophiesUi.shelfAt)
        assertEquals("Coral Quest", said("trophies-game"))
        key(down); comes("Lantern Bay")
        assertEquals("gone to, it stays", null, TrophiesUi.shelf?.game)
        close()
    }

    /** The bottom screen while the home bar's Trophies button is highlighted, with nothing but Tandem's own. */
    private fun homeCard(name: String, unlocked: Map<String, Long>, tag: String = "en", theme: String? = null) {
        open(tag, theme = theme) { TrophyChoices.goals = true; ExtrasStore.updateTrophies { it.copy(unlocked = unlocked) } }
        assertTrue(TrophyFeats.all.all { it.from == FeatFrom.Tandem })
        rule.runOnUiThread { TrophiesUi.close(); Selection.current = Selected.Bar("achievements"); TopBarFocus.hold(this, true) }; settle(2500)
        save(name)
        rule.runOnUiThread { TopBarFocus.hold(this, false) }; close()
    }
    @Test fun homeNoDay() = homeCard("home-1-no-day", emptyMap())
    @Test fun homeNoDayArabic() = homeCard("home-1-no-day", emptyMap(), "ar")
    @Test fun homeNoDayPaper() = homeCard("home-1-no-day-paper", emptyMap(), theme = "paper")
    @Test fun homeOne() = homeCard("home-2-one", mapOf("hour" to now - 2 * day))
    @Test fun homeTwo() = homeCard("home-3-two", mapOf("hour" to now - 80 * day, "ten-hours" to now - 60 * day))

    /** What is chosen and the Y menu, the same in Play next, the Journal, Trophies and Stats: one shot of each per tool. */
    private fun same(name: String, tag: String, theme: String?, one: One? = null) {
        open(tag, one, theme)
        key(a); key(down); save("same-row-$name")
        button(Button.Y); save("same-menu-$name")
        close()
    }
    @Test fun sameDark() = same("dark", "en", null)
    @Test fun samePaper() = same("paper", "en", "paper")
    @Test fun sameSmall() = same("small", "fr", null, One(640, 480))
    @Test fun sameArabic() = same("dark", "ar", null)

    @Test fun lightPaper() = others("paper", "en", null, "paper")
    @Test fun lightPaperArabic() = others("paper", "ar", null, "paper")
    @Test fun lightMist() { open("en", theme = "mist"); save("look-mist"); close() }
    @Test fun lightPaperSmall() = single("paper-43", "ar", One(640, 480), "paper")
    @Test fun looks() { open("en", theme = "paper"); save("look-paper"); close() }
    @Test fun looksOled() { open("en", theme = "oled"); save("look-oled"); close() }

    private fun single(name: String, tag: String, of: One, theme: String? = null) {
        open(tag, of, theme)
        save("$name-1")
        key(a); key(down)
        assertEquals(Zone.List, TrophiesUi.zone)
        save("$name-2-list")
        rule.runOnUiThread { TrophiesUi.back(); TrophiesUi.more() }; settle()
        save("$name-3-accounts")
        key(b)
        rule.runOnUiThread { TrophiesUi.changeLayout() }; settle(1500)
        save("$name-4-change")
        key(b)
        close()
    }

    @Test fun one169() = single("one-169", "en", One(854, 480))
    @Test fun one43() = single("one-43", "en", One(640, 480))
    @Test fun one43Arabic() = single("one-43", "ar", One(640, 480))
    @Test fun one43Large() = single("one-43-large", "fr", One(569, 427, 1.3f))
    @Test fun one43Japanese() = single("one-43", "ja", One(640, 480))

    /** Every language on the two screens: the words fit. */
    @Test fun spanish() { open("es"); save("words"); close() }
    @Test fun french() { open("fr"); save("words"); close() }
    @Test fun japanese() { open("ja"); save("words"); close() }
    @Test fun portuguese() { open("pt-BR"); save("words"); close() }
    @Test fun chinese() { open("zh-CN"); save("words"); close() }
}
