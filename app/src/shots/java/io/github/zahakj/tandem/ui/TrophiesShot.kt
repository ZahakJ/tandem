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
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.FeatView
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.PlayNextState
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Trophies in the whole of Tandem, both screens side by side, over the made-up library with made-up achievements:
 * trophies/<what>-<language>.png. On the way it checks what the buttons and the two filters do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class TrophiesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "trophies").apply { mkdirs() } }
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

    /** 96 h 30 min in all, most of it in one game: "100 hours" and "100 hours in one game" are both within reach. */
    private fun played() {
        val now = System.currentTimeMillis()
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, timeToBeat = null) } })
        fun set(title: String, change: (GameMeta) -> GameMeta) = Store.update(game(title).key, change)
        set("Lantern Bay") { it.copy(playSeconds = 81 * hour, playCount = 30, lastPlayed = now - 4 * day, status = "finished", finishedAt = now - 40 * day, statusAt = now - 40 * day) }
        set("Coral Quest") { it.copy(playSeconds = 10 * hour + 1800, playCount = 6, lastPlayed = now - 3 * day) }
        set("Tiny Tactics") { it.copy(playSeconds = 5 * hour, playCount = 5, lastPlayed = now - 20 * day, status = "completed", finishedAt = now - 200 * day, statusAt = now - 200 * day) }
        // The days Tandem's own were earned: what this play has earned, two of them in the last month.
        ExtrasStore.updateTrophies { it.copy(unlocked = mapOf("hour" to now - 80 * day, "ten-hours" to now - 60 * day, "credits" to now - 40 * day, "devoted" to now - 12 * day, "completionist" to now - 3 * day)) }
    }

    /** A badge of an achievement's own, drawn here: a made-up picture in a file, as a service would give one. */
    private fun badge(name: String, ink: Int, draw: (android.graphics.Canvas, android.graphics.Paint) -> Unit): String {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawColor(0xFF1D2A44.toInt())
        draw(c, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "badge-$name.png")
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return file.absolutePath
    }

    /** Made-up achievements: a game two away from done with one that can be missed, one barely begun, one all done. */
    private fun achievements() {
        val now = System.currentTimeMillis()
        val coral = game("Coral Quest")
        val comet = game("Comet Courier")
        val tiny = game("Tiny Tactics")
        val lighthouse = badge("lighthouse", 0xFFEAF2FF.toInt()) { c, p ->
            c.drawPath(android.graphics.Path().apply { moveTo(40f, 34f); lineTo(56f, 34f); lineTo(62f, 78f); lineTo(34f, 78f); close() }, p)
            c.drawPath(android.graphics.Path().apply { moveTo(48f, 14f); lineTo(58f, 28f); lineTo(38f, 28f); close() }, p)
        }
        val post = badge("post", 0xFFFFC38F.toInt()) { c, p ->
            c.drawPath(android.graphics.Path().apply { moveTo(54f, 12f); lineTo(26f, 52f); lineTo(44f, 52f); lineTo(40f, 84f); lineTo(70f, 42f); lineTo(52f, 42f); close() }, p)
        }
        val pearl = badge("pearl", 0xFFFFF1F6.toInt()) { c, p -> c.drawCircle(48f, 50f, 22f, p) }
        val board = badge("board", 0xFFD8F5C8.toInt()) { c, p -> c.drawRect(22f, 22f, 48f, 48f, p); c.drawRect(48f, 48f, 74f, 74f, p) }
        TrophyFeats.extra =
            Feats.ofGame(FeatFrom.Retro, coral.key, coral.title, 1000, listOf(
                FeatItem("1", "First dive", "Reach the reef.", true, now - 9 * day, 800, badge = pearl),
                FeatItem("2", "Pearl diver", "Find ten pearls.", true, now - 5 * day, 420, badge = pearl),
                FeatItem("3", "Lighthouse keeper", "Light all four lighthouses.", false, holders = 90, missable = true, badge = lighthouse),
                FeatItem("4", "Deep blue", "Reach the trench.", false, holders = 310),
            )) +
            Feats.ofGame(FeatFrom.Steam, comet.key, comet.title, 0, (1..20).map { FeatItem("$it", if (it == 3) "Express post" else "Route $it", "Finish route $it without falling.", it <= 2, if (it <= 2) now - it * day else 0, badge = if (it != 2) post else "") }) +
            Feats.ofGame(FeatFrom.Retro, tiny.key, tiny.title, 500, listOf(FeatItem("1", "Checkmate", "Win the last battle.", true, now - 31 * day, 5, badge = board), FeatItem("2", "Opening move", "Win a battle.", true, now - 60 * day, 450, badge = board)))
        // What a service would list as earned lately: the made-up ones of the last 30 days.
        TrophyMore.extraRecent = TrophyFeats.extra.filter { it.earned && it.earnedAt >= now - 30 * day }.map {
            RecentUnlock("x:" + it.key, it.title, it.gameTitle, io.github.zahakj.tandem.Dates.main(it.earnedAt, io.github.zahakj.tandem.DateKind.Date), it.badge, it.earnedAt, it.from == FeatFrom.Steam, it.detail)
        }
    }

    private fun open(tag: String, one: Boolean = false, fresh: Boolean = false) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves")) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        PlayNextStore.update { it.copy(notNow = emptyMap(), view = PlayNextState.ONE) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        PlayNextUi.close(); TrophiesUi.close(); TrophyMore.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        if (fresh) {
            // Somebody who has just set Tandem up: nothing played, nothing finished, no account.
            Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, finishedAt = 0, timeToBeat = null) } })
            ExtrasStore.updateTrophies { it.copy(unlocked = emptyMap()) }
            TrophyFeats.extra = emptyList(); TrophyMore.extraRecent = emptyList()
        } else {
            played()
            achievements()
        }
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

    private fun key(code: Int) { rule.runOnUiThread { TrophiesUi.onKey(code, true, 0); TrophiesUi.onKey(code, false, 0) }; settle(600) }
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN

    private fun pages(tag: String) {
        open(tag)
        val next = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT

        // It opens on the closest: 96 h 30 min of the hundred hours.
        rule.runOnUiThread { TrophiesUi.show() }; settle(2500)
        assertTrue(TrophiesUi.showing)
        assertEquals("t:hundred-hours", TrophiesUi.feat?.key)
        rule.onNodeWithTag("trophies-title").assertTextEquals(Tx.s(R.string.stats_trophy_hundred_hours))
        rule.onNodeWithTag("trophies-kicker").assertTextEquals(Tx.s(R.string.trophies_near))
        assertTrue("only what is locked, the nearest first", TrophiesUi.list.none { it.earned } && TrophiesUi.list.zipWithNext().all { (a, b) -> a.progress >= b.progress })
        assertEquals("one row for a game, however many it has left", 1, TrophiesUi.list.count { it.game == game("Comet Courier").key })
        save("t-1-opens")

        // On to a game's achievement: its game's picture, how many are left there, how rare, and that it can be missed.
        while (TrophiesUi.feat?.game != game("Coral Quest").key) { val at = TrophiesUi.index; key(next); assertTrue("the list ended before the game", TrophiesUi.index > at) }
        assertEquals("Lighthouse keeper", TrophiesUi.feat?.title)
        rule.onNodeWithTag("trophies-facts").assertTextEquals(TrophyText.facts(TrophiesUi.feat!!))
        assertTrue(TrophyText.facts(TrophiesUi.feat!!).contains(Tx.s(R.string.trophies_players_have, 9)))
        save("t-2-a-game")

        // Up from the first row are the filters; a source to the side changes the list at once.
        while (TrophiesUi.index > 0) key(up)
        key(up)
        assertEquals(TrophiesUi.ROW_FROM, TrophiesUi.row)
        key(next)
        assertEquals(FeatFrom.Tandem, TrophiesUi.from)
        assertTrue(TrophiesUi.list.isNotEmpty() && TrophiesUi.list.all { it.from == FeatFrom.Tandem })
        save("t-3-tandem")
        key(if (next == KeyEvent.KEYCODE_DPAD_LEFT) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(null, TrophiesUi.from)

        // What can be missed: the one, and nothing else.
        key(up)
        assertEquals(TrophiesUi.ROW_VIEW, TrophiesUi.row)
        repeat(3) { key(next) }
        assertEquals(FeatView.Missable, TrophiesUi.view)
        assertEquals(listOf("Lighthouse keeper"), TrophiesUi.list.map { it.title })
        save("t-4-can-be-missed")

        // Everything: the earned first, the newest of them first.
        rule.runOnUiThread { TrophiesUi.pickView(FeatView.All) }; settle()
        key(down); key(down)
        assertEquals(TrophiesUi.ROW_LIST, TrophiesUi.row)
        assertTrue(TrophiesUi.feat!!.earned)
        save("t-5-all")

        // Nothing to show is said, kindly.
        rule.runOnUiThread { TrophiesUi.pickView(FeatView.Missable); TrophiesUi.pickFrom(FeatFrom.Tandem) }; settle()
        rule.onNodeWithTag("trophies-none").assertTextEquals(Tx.s(R.string.trophies_none_missable))
        save("t-6-nothing")

        // The finished games are a view: the latest first with its day, and A would start it.
        rule.runOnUiThread { TrophiesUi.pickFrom(null); TrophiesUi.pickView(FeatView.Finished) }; settle(2000)
        assertEquals(listOf("Lantern Bay", "Tiny Tactics"), TrophiesUi.list.map { it.title })
        rule.onNodeWithTag("trophies-title").assertTextEquals("Lantern Bay")
        rule.onNodeWithTag("trophies-kicker").assertTextEquals(io.github.zahakj.tandem.data.GameStatus.Finished.label)
        assertEquals(game("Lantern Bay").key, TrophiesUi.game?.key)
        save("t-7-finished")

        // Y: the accounts, and what was earned in the last 30 days from every source, the newest first.
        rule.runOnUiThread { TrophiesUi.pickView(FeatView.Closest); TrophiesUi.onButton(Button.Y) }; settle(2000)
        assertTrue(TrophyMore.open)
        assertEquals(listOf("Route 1", "Completionist", "Route 2", "Pearl diver", "First dive", "Devoted").size, TrophyMore.recent.size)
        assertTrue(TrophyMore.recent.zipWithNext().all { (a, b) -> a.at >= b.at })
        assertTrue("nothing older than 30 days", TrophyMore.recent.none { it.title == "Checkmate" })
        save("t-8-more")
        // Down to an unlock: the page shows it, and A goes to it in the list.
        repeat(TrophyMore.ACCOUNTS) { key(down); assertEquals(null, TrophyMore.shown?.key?.takeIf { TrophyMore.at < TrophyMore.ACCOUNTS }) }
        while (TrophyMore.shown?.key != "t:completionist") { val at = TrophyMore.at; key(down); assertTrue("the unlocks ended first", TrophyMore.at > at) }
        assertEquals("t:completionist", TrophyMore.shown?.key)
        rule.onNodeWithTag("trophies-title").assertTextEquals(Tx.s(R.string.stats_trophy_completionist))
        save("t-9-more-unlock")
        rule.runOnUiThread { TrophiesUi.onKey(KeyEvent.KEYCODE_BUTTON_A, true, 0); TrophiesUi.onKey(KeyEvent.KEYCODE_BUTTON_A, false, 0) }; settle()
        assertFalse(TrophyMore.open)
        assertEquals(FeatView.All, TrophiesUi.view)
        assertEquals("t:completionist", TrophiesUi.feat?.key)
        // Y and B: there and back, the list as it was.
        rule.runOnUiThread { TrophiesUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { TrophiesUi.back() }; settle()
        assertFalse(TrophyMore.open)
        assertTrue(TrophiesUi.open)

        // B leaves on its press; the rest of that press, repeats and release, goes nowhere. A held Y finds no tile to pick up.
        assertFalse("the page has Y to itself", gridCanGrab())
        val b = KeyEvent.KEYCODE_BUTTON_B
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(TrophiesUi.onKey(b, true, 0), !TrophiesUi.open, TrophiesUi.onKey(b, true, 1), TrophiesUi.onKey(b, false, 0), !TrophiesUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
        assertFalse(TrophiesUi.open)
        rule.runOnUiThread { PlayNextUi.show(); PlayNextUi.goPlace(2) }; settle(2500)
        assertTrue(TrophiesUi.showing)
        assertFalse(PlayNextUi.open)
        // B leaves the places for where they were opened from; a Home press puts away whichever is open.
        rule.runOnUiThread { TrophiesUi.back() }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { TrophiesUi.show(); Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) }; settle()
        assertFalse(Places.open)
        // Another screen opening puts it away too.
        rule.runOnUiThread { TrophiesUi.show(); Nav.goNow(Route.Widgets) }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { while (Nav.back()) Unit }; settle()
    }

    @Test fun english() = pages("en")

    @Test fun arabic() = pages("ar")

    /** Nothing earned yet: the nearest trophy, and a shelf with the places for the first medals marked out. */
    private fun newPlayer(tag: String) {
        open(tag, fresh = true)
        rule.runOnUiThread { TrophiesUi.show() }; settle(2500)
        assertTrue(TrophyFeats.all.none { it.earned })
        assertTrue(TrophiesUi.feat != null)
        rule.onNodeWithTag("trophies-first").assertTextEquals(Tx.s(R.string.trophies_shelf_first))
        // A best of nothing says nothing: how far it is instead.
        val monthly = TrophyFeats.all.first { it.key == "t:monthly" }
        assertEquals(Tx.p(R.plurals.trophies_count_to_go, 12, 12), TrophyText.right(monthly))
        save("new-1-opens")
        rule.runOnUiThread { TrophiesUi.pickView(FeatView.Finished) }; settle()
        rule.onNodeWithTag("trophies-none").assertTextEquals(Tx.s(R.string.trophies_none_finished))
        rule.runOnUiThread { TrophiesUi.onButton(Button.Y) }; settle(2000)
        rule.onNodeWithTag("trophies-recent-none").assertTextEquals(Tx.s(R.string.accounts_achievements_none))
        save("new-2-more")
        rule.runOnUiThread { TrophiesUi.close() }; settle()
    }

    @Test fun newPlayerEnglish() = newPlayer("en")

    @Test fun newPlayerArabic() = newPlayer("ar")

    @Test fun oneScreen() {
        open("en", one = true)
        rule.runOnUiThread { TrophiesUi.show() }; settle(2500)
        save("one-1-opens")
        key(up)
        assertTrue(TrophiesUi.deck)
        save("one-2-list")
        rule.runOnUiThread { TrophiesUi.onButton(Button.Y) }; settle(2000)
        assertTrue(TrophyMore.open && TrophiesUi.deck)
        save("one-3-more")
        rule.runOnUiThread { TrophiesUi.back() }; settle()
        assertFalse(TrophyMore.open)
        key(up)
        assertTrue(TrophiesUi.deck)
        rule.runOnUiThread { TrophiesUi.back() }; settle()
        assertFalse(TrophiesUi.deck)
        assertTrue(TrophiesUi.open)
        rule.runOnUiThread { TrophiesUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }
}
