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
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatSort
import io.github.zahakj.tandem.data.FeatView
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.AchievementsUi.Zone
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
 * Achievements in the whole of Tandem, over the made-up library with made-up achievements and badges: on two screens at
 * the size of the real ones, and on one at 16:9, 4:3 and 640x480. achievements/<what>-<language>.png. On the way it
 * checks what the buttons and a finger do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3180dp-h1100dp-land-mdpi")
class AchievementsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "achievements").apply { mkdirs() } }
    private lateinit var tag: String

    /** One screen in dp and its density; null: the two of a dual-screen handheld. */
    private class One(val w: Int, val h: Int, val font: Float = 1f, val density: Float = 2f)
    private var one: One? = null

    private fun settle(ms: Int = 1200) {
        repeat(ms / 100) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(10) }
    }

    /** Until every badge asked for is in the picture. */
    private fun badges() {
        var n = 0
        while (n++ < 100 && Badges.underway) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); settle(100) }
        assertFalse("the badges came", Badges.underway)
    }

    private fun save(name: String) {
        if (!name.startsWith("move-")) badges()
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
            File(out, "achievements-$part.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            b.recycle()
        }
        all.recycle()
    }

    private val now = System.currentTimeMillis()
    private val day = 86_400_000L
    private fun game(title: String): Game = Libraries.games.first { it.title == title }

    private fun set(title: String, earned: Int, total: Int, from: FeatFrom = FeatFrom.Retro, badges: Boolean = true): List<Feat> =
        MadeFeats.set(ApplicationProvider.getApplicationContext(), game(title), earned, total, from, badges, now)

    private fun usual() {
        GameFeats.extra = set("Coral Quest", 12, 30) + set("Lantern Bay", 9, 15) + set("Sky Relay", 16, 18) + set("Echo Shrine", 4, 24, FeatFrom.Steam) + set("Glass Garden", 8, 8) + set("Star Kite Racing", 0, 31, badges = false)
        val order = listOf("Coral Quest", "Lantern Bay", "Sky Relay", "Echo Shrine", "Glass Garden", "Star Kite Racing")
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(lastPlayed = order.indexOf(g.title).let { if (it < 0) 0 else now - it * day - 3_600_000L }) } })
    }

    /** Sixty games of one to eighty achievements each, some done and some not begun. */
    private fun many() {
        val base = Libraries.all.orEmpty()
        Libraries.all = base.map { l -> PlatformLibrary(l.platform, l.games + (2..4).flatMap { n -> l.games.map { g -> Game(g.platform, File(g.file.parentFile, "${g.title} $n.bin"), "${g.title} $n", null) } }, l.art) }
        Store.updateAll(Libraries.games.filter { it.title.last().isDigit() }.associate { g -> g.key to { m: GameMeta -> game(g.title.dropLast(2)).meta.let { of -> m.copy(box = of.box, hero = of.hero) } } })
        GameFeats.extra = Libraries.games.take(60).flatMapIndexed { i, g -> val total = 1 + i * 37 % 80; set(g.title, when (i % 5) { 0 -> total; 1 -> 0; else -> total * (i % 7) / 7 }, total, if (i % 3 == 0) FeatFrom.Steam else FeatFrom.Retro) }
    }

    private fun open(tag: String, one: One? = null, theme: String? = null, fill: () -> Unit = ::usual) {
        this.tag = tag; this.one = one
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves", theme = theme ?: it.look.theme)) }
        SystemPrefs.update { it.copy(singleScreen = one != null) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        Places.closeAll(); AchievementAccounts.close(); Badges.forgetMemory()
        io.github.zahakj.tandem.data.ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }
        AchievementChoices.by = FeatSort.Played; AchievementChoices.secrets = false; AchievementChoices.source = null
        GameFeats.extra = emptyList(); AchievementAccounts.extraRecent = emptyList()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        fill()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    if (one != null) Screen((one.w * one.density).toInt(), (one.h * one.density).toInt(), one.density, one.font) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } } }
                    else {
                        Screen(1920, 1080, 369f / 160f, 1f) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } } }
                        Box(Modifier.size(20.toDpHere()))
                        Screen(1240, 1080, 369f / 160f, 1f) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                    }
                }
            }
        }
        settle(2500)
        rule.runOnUiThread { AchievementsUi.show() }; settle(3500)
        assertTrue(AchievementsUi.showing)
    }

    @androidx.compose.runtime.Composable
    private fun Int.toDpHere() = with(LocalDensity.current) { toDp() }

    @androidx.compose.runtime.Composable
    private fun Screen(w: Int, h: Int, density: Float, font: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
        // As large as it says it is: the pages for a small screen ask that (oneNarrow).
        val here = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current).apply { screenWidthDp = (w / density).toInt(); screenHeightDp = (h / density).toInt(); fontScale = font }
        Box(Modifier.size(w.toDpHere(), h.toDpHere()).clipToBounds()) { CompositionLocalProvider(LocalDensity provides Density(density, font), androidx.compose.ui.platform.LocalConfiguration provides here) { content() } }
    }

    /** The words of every [tag] in view: only what is placed counts. */
    private fun names(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { n -> val t = androidx.compose.ui.semantics.SemanticsProperties.Text; (if (t in n.config) n else n.children.first()).config[t].joinToString("") { it.text } }

    private fun key(code: Int) { rule.runOnUiThread { AchievementsUi.onKey(code, true, 0); AchievementsUi.onKey(code, false, 0) }; settle(500) }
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
    private fun button(which: Button) { rule.runOnUiThread { AchievementsUi.onButton(which) }; settle(700) }

    /** Through the page by buttons, two screens. */
    private fun through(tag: String) {
        open(tag)
        val coral = game("Coral Quest").key
        assertEquals("the game last played leads", coral, AchievementsUi.shelf?.game)
        assertEquals("Coral Quest", said("achievements-title"))
        save("a-1-opens"); if (tag == "en") guide()
        key(down)
        assertEquals(game("Lantern Bay").key, AchievementsUi.shelf?.game)
        assertEquals("the art's words go along", "Lantern Bay", said("achievements-title"))
        save("a-2-second")
        key(down); key(down); key(down); save("a-3-finished-one"); key(up); key(up); key(up); key(up)
        assertEquals(coral, AchievementsUi.shelf?.game)
        key(a)
        assertEquals(Zone.List, AchievementsUi.zone)
        val first = AchievementsUi.feat!!
        assertFalse("it opens on what comes next", first.earned)
        assertEquals(first.title, said("achievements-title"))
        save("b-1-game")
        key(next); assertEquals(FeatView.All, AchievementsUi.view); save("b-2-all")
        button(Button.R1); assertEquals(FeatView.Missable, AchievementsUi.view)
        assertTrue(AchievementsUi.list.isNotEmpty() && AchievementsUi.list.all { it.missable && !it.earned })
        save("b-3-missable")
        button(Button.R1); assertEquals(FeatView.Earned, AchievementsUi.view); key(down); save("b-4-earned")
        assertTrue(AchievementsUi.feat!!.earned)
        button(Button.Y); assertTrue(ToolMenu.isOf(AchievementsUi.MENU)); save("b-5-menu")
        // Days and back: the Journal in its place, then this page as it was left.
        val stood = AchievementsUi.feat?.key
        pick("days"); settle()
        assertTrue("the Journal is in front", JournalUi.showing && !AchievementsUi.showing)
        rule.runOnUiThread { JournalUi.close() }; settle()
        assertTrue(AchievementsUi.showing)
        assertEquals("on the one left", stood, AchievementsUi.feat?.key)
        key(b)
        assertEquals(Zone.Games, AchievementsUi.zone)
        assertEquals("on the game left", coral, AchievementsUi.shelf?.game)
        button(Button.Y); save("a-4-menu")
        rule.runOnUiThread { ToolMenu.close(); AchievementsUi.more() }; settle(1500)
        assertTrue(AchievementAccounts.open)
        key(down); save("a-5-accounts"); key(b)
        assertFalse(AchievementAccounts.open)
        assertFalse("the page has Y to itself", gridCanGrab())
        // B goes back on its press; the rest of that press goes nowhere.
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(AchievementsUi.onKey(b, true, 0), !AchievementsUi.open, AchievementsUi.onKey(b, true, 1), AchievementsUi.onKey(b, false, 0), !AchievementsUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
        // Y on a game opens its own list, and B from there closes the page.
        rule.runOnUiThread { AchievementsUi.showGame(game("Sky Relay")) }; settle(2500)
        assertEquals(Zone.List, AchievementsUi.zone); assertEquals("Sky Relay", AchievementsUi.shelf?.title)
        key(b); assertFalse(AchievementsUi.open)
        rule.runOnUiThread { AchievementsUi.showGame(game("Comet Courier")) }; settle(2500)
        save("b-6-nothing-known"); key(b)
        // Home, and another screen opening, put it away.
        rule.runOnUiThread { AchievementsUi.show(); Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { AchievementsUi.show(); Nav.goNow(Route.Widgets) }; settle()
        assertFalse(Places.open)
        rule.runOnUiThread { while (Nav.back()) Unit }; settle()
        // Make it yours has it on Tools, the page itself over the home.
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Tools); Studio.pickTool(ToolPlans.Achievements) }; settle(2500)
        rule.onNodeWithTag("achievements").assertExists()
        save("a-6-make-it-yours")
        rule.runOnUiThread { Studio.pickTool(ToolPlans.PlayNext); Studio.close() }; settle()
    }

    @Test fun english() = through("en")
    @Test fun arabic() = through("ar")

    private fun close() { rule.runOnUiThread { AchievementsUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle(300) }
    private fun pick(id: String) { rule.runOnUiThread { ToolMenu.pick(id) }; settle(900) }

    @Test fun manyAndLong() {
        open("en", fill = ::many)
        assertEquals(60, AchievementsUi.data.games.size)
        repeat(30) { rule.runOnUiThread { AchievementsUi.step(1) } }; settle(); save("many-1-middle")
        repeat(60) { rule.runOnUiThread { AchievementsUi.step(1) } }; settle()
        assertEquals(59, AchievementsUi.gameAt); save("many-2-end")
        close()
        // Five thousand in one game.
        rule.runOnUiThread { GameFeats.extra = set("Coral Quest", 1200, 5000); AchievementsUi.show() }; settle(3500)
        key(a); repeat(300) { rule.runOnUiThread { AchievementsUi.step(1) } }; settle(); assertEquals(300, AchievementsUi.listAt); save("many-3-five-thousand")
        close()
    }

    /** Every frame after a press: the highlight has set off in the first one, and it never leaves the page. */
    @Test fun theFirstFrame() = frames("en")
    @Test fun theFirstFrameArabic() = frames("ar")
    private fun frames(tag: String) {
        open(tag); key(a)
        rule.runOnUiThread { AchievementsUi.onKey(down, true, 0) }
        repeat(8) { i -> Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); save("move-$i") }
        close()
    }

    /**
     * The page as it opens, frame by frame: once it is more there than the dimmed home it is never darker than the page before it
     * and the one it becomes. Until then the home goes dim, as it does for every page that opens over it.
     */
    private fun opens(name: String, one: One? = null, theme: String? = null, still: Boolean = false) {
        open("en", one, theme); close(); settle(2500)
        if (still) Store.updateSettings { it.copy(reduceMotion = true) }
        val w = one?.let { (it.w * it.density).toInt() } ?: 1920; val h = one?.let { (it.h * it.density).toInt() } ?: 1080
        if (one != null) { rule.runOnUiThread { SystemPrefs.update { it.copy(singleScreen = true) } }; settle(1000) }
        // On one screen the picture is the part beside the list, or over it.
        val (pw, ph) = if (one == null) w to h else if (w < h * 1.5f) w to (h * 0.35f).toInt() else (w * 0.4f).toInt() to h
        val cw = 320; val ch = cw * h / w; val shown = listOf(0, 2, 4, 6, 8, 10, 14, 22, 28, 34, 40, 59)
        val all = Bitmap.createBitmap(shown.size * (cw + 4), ch, Bitmap.Config.ARGB_8888); val to = android.graphics.Canvas(all)
        val parts = ArrayList<Float>()
        fun see(i: Int) {
            val b = SettingsClarityShot.picture(rule.activity)
            val px = IntArray(pw * ph).also { b.getPixels(it, 0, pw, 0, 0, pw, ph) }
            parts += px.count { p -> ((p shr 16 and 255) * 54 + (p shr 8 and 255) * 183 + (p and 255) * 19) shr 8 < 20 } / px.size.toFloat()
            shown.indexOf(i).takeIf { it >= 0 }?.let { x -> to.drawBitmap(b, android.graphics.Rect(0, 0, w, h), android.graphics.Rect(0, 0, cw, ch).apply { offset(x * (cw + 4), 0) }, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
            b.recycle()
        }
        see(-1)
        // The art comes late, as from a slow card: what the page is until then is what is looked at.
        val late = java.util.concurrent.atomic.AtomicBoolean(true)
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(rule.activity).components { add(coil.intercept.Interceptor { c -> while (late.get()) kotlinx.coroutines.delay(5); c.proceed(c.request) }) }.build())
        rule.runOnUiThread { AchievementsUi.show() }
        // A picture's own fade goes by the system's clock, all else by the frames: both move on 16 ms a frame here.
        val steps = ArrayList<Long>()
        for (i in 0 until 60) {
            if (i == 24) late.set(false)
            val from = android.os.SystemClock.uptimeMillis()
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); Thread.sleep(4)
            val went = android.os.SystemClock.uptimeMillis() - from; steps += went
            if (went < 16) org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(16 - went))
            see(i)
        }
        late.set(false); settle(2500); see(-1)
        // Until it has come: a page still without it would excuse any dark before.
        var more = 0
        while (parts.last() > 0.6f && more++ < 30) { Thread.sleep(50); settle(500); parts.removeAt(parts.lastIndex); see(-1) }
        assertTrue("$name: the art came", parts.last() < 0.6f)
        File(dir, "opens-$name.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
        all.recycle()
        File(dir, "opens-$name.txt").writeText(parts.joinToString(" ") { "%.0f".format(it * 100) } + "\nclock " + steps.joinToString(" "))
        Store.updateSettings { it.copy(reduceMotion = false) }; close()
        val most = maxOf(parts.first(), parts.last())
        val seen = parts.drop(2 + (Motion.turnOutMs + Motion.turnInMs / 2) / 16)
        assertTrue("$name: ${"%.0f".format(seen.max() * 100)} of 100 dark in frame ${parts.lastIndexOf(seen.max())}, ${"%.0f".format(most * 100)} before or after", seen.max() <= most + 0.15f)
    }
    @Test fun opensNeverDark() = opens("two")
    @Test fun opensNeverDarkLight() = opens("two-paper", theme = "paper")
    @Test fun opensNeverDarkStill() = opens("two-still", theme = "paper", still = true)
    @Test fun opensNeverDarkSmall() = opens("one-43", One(640, 480))
    @Test fun opensNeverDarkWide() = opens("one-169", One(854, 480), "paper")

    /** Everywhere, or one source: from the Y menu, kept, and never in the way of an achievement asked for. */
    @Test fun oneSource() {
        open("en")
        val steam = game("Echo Shrine").key
        assertEquals(listOf(FeatFrom.Retro, FeatFrom.Steam), GameFeats.sources)
        // The same gathered again leaves the page as it is.
        val stood = GameFeats.page
        val again = Thread { kotlinx.coroutines.runBlocking { GameFeats.load() } }.apply { start() }
        settle(1500); again.join(5000)
        assertFalse("it was gathered", again.isAlive)
        assertTrue("nothing new, nothing made anew", stood === GameFeats.page)
        button(Button.Y); pick("source")
        assertEquals("source", ToolMenu.choosing)
        assertEquals("on the one chosen now", 1, ToolMenu.at)
        save("s-1-sources")
        pick("ch:${1 + GameFeats.sources.indexOf(FeatFrom.Steam)}")
        assertEquals(listOf(steam), AchievementsUi.data.games.map { it.game })
        key(a); save("s-2-steam-game"); key(b)
        close(); rule.runOnUiThread { AchievementsUi.show() }; settle(1500)
        assertEquals("it is remembered", listOf(steam), AchievementsUi.data.games.map { it.game })
        // One from elsewhere is asked for: it shows, and the next opening is as chosen.
        close()
        val coral = GameFeats.all.first { it.game == game("Coral Quest").key }
        rule.runOnUiThread { AchievementsUi.want(coral.key); AchievementsUi.show() }; settle(2000)
        assertEquals(coral.key, AchievementsUi.feat?.key)
        close(); rule.runOnUiThread { AchievementsUi.show() }; settle(1500)
        assertEquals(FeatFrom.Steam, GameFeats.source)
        // One of the latest under the accounts, from elsewhere too: its own game's list, not the first one of the page.
        rule.runOnUiThread {
            AchievementAccounts.extraRecent = listOf(RecentUnlock(coral.key, coral.title, coral.gameTitle, "", "", now, false, ""))
            AchievementsUi.more(); AchievementAccounts.goTo(AchievementAccounts.ACCOUNTS + AchievementAccounts.recent.indexOfFirst { it.key == coral.key }); AchievementAccounts.act()
        }; settle(2000)
        assertEquals(coral.key, AchievementsUi.feat?.key)
        AchievementAccounts.extraRecent = emptyList()
        close(); rule.runOnUiThread { AchievementsUi.show() }; settle(1500)
        rule.runOnUiThread { AchievementsUi.keepTo(null) }; settle(900)
        // The finished games, in Stats: B comes back to the game left.
        rule.runOnUiThread { Store.update(game("Glass Garden").key) { it.copy(status = "finished", finishedAt = now) }; AchievementsUi.pickGame(1) }; settle(900)
        val left = AchievementsUi.shelf?.key
        button(Button.Y); pick("finished")
        assertTrue(JournalUi.showing && !AchievementsUi.showing)
        assertEquals(StatStep.Status("finished"), JournalUi.step)
        rule.runOnUiThread { JournalUi.back() }; settle()
        assertTrue(AchievementsUi.showing && !JournalUi.open)
        assertEquals(left, AchievementsUi.shelf?.key)
        // One source alone: nothing to choose.
        rule.runOnUiThread { GameFeats.extra = set("Coral Quest", 3, 9); AchievementChoices.by = FeatSort.Earned }; settle(900)
        button(Button.Y)
        assertTrue(ToolMenu.rows.none { it.id == "source" })
        rule.runOnUiThread { ToolMenu.close() }; settle(300)
        close()
    }

    /** A game whose picture can't be read doesn't keep the art of the one before; a game with no art has a page too. */
    @Test fun brokenAndNoArt() {
        open("en")
        val bad = File(dir, "broken.jpg").apply { writeBytes(ByteArray(2000) { 7 }) }
        rule.runOnUiThread { Store.update(game("Lantern Bay").key) { it.copy(hero = bad.path, box = bad.path) }; Store.update(game("Sky Relay").key) { it.copy(hero = null, box = null) } }; settle(600)
        key(down); settle(3000); save("broken-1")
        key(down); settle(3000); save("broken-2-no-art")
        close()
    }

    @Test fun theFewCases() {
        open("en") { GameFeats.extra = set("Coral Quest", 0, 1) }; save("few-1-one"); close()
        rule.runOnUiThread { GameFeats.extra = set("Coral Quest", 20, 20) + set("Sky Relay", 9, 9); AchievementsUi.show(); AchievementChoices.by = FeatSort.Earned }; settle(2500); key(a); save("few-2-all-earned"); close()
        rule.runOnUiThread { GameFeats.extra = emptyList(); AchievementsUi.show(); AchievementChoices.by = FeatSort.Nearest }; settle(2500)
        assertEquals("the page's name once", 1, listOf("achievements-title").sumOf { t -> names(t).count { it == Tx.s(R.string.apps_achievements_title) } })
        assertTrue("where to sign in is right there", AchievementAccounts.open)
        save("few-3-no-account"); close()
    }

    private fun noAccount(name: String, tag: String, one: One?, theme: String? = null) { open(tag, one, theme) { }; save(name); close() }
    @Test fun noAccountSquare() = noAccount("one-43-no-account", "en", One(640, 480))
    @Test fun noAccountWide() = noAccount("one-169-no-account", "ar", One(854, 480), "paper")

    /** The bottom screen while the home bar's button is highlighted. */
    private fun homeCard(name: String, tag: String, theme: String? = null) {
        open(tag, theme = theme)
        rule.runOnUiThread { AchievementsUi.close(); Selection.current = Selected.Bar("achievements"); TopBarFocus.hold(this, true) }; settle(2500)
        save(name)
        rule.runOnUiThread { TopBarFocus.hold(this, false) }; close()
    }
    @Test fun home() = homeCard("home", "en")
    @Test fun homeArabic() = homeCard("home-paper", "ar", "paper")

    private fun look(theme: String, tag: String = "en") { open(tag, theme = theme); save("look-$theme-1"); key(a); key(down); save("look-$theme-2"); button(Button.Y); save("look-$theme-3-menu"); close() }
    @Test fun paper() = look("paper")
    @Test fun paperArabic() = look("paper", "ar")
    @Test fun mist() = look("mist")
    @Test fun oled() = look("oled")

    private fun layout(id: String) { rule.runOnUiThread { io.github.zahakj.tandem.data.ToolsStore.update(ToolPlans.Achievements) { it.withLayout(ToolPlans.Achievements, id) }; AchievementsUi.relaid(true) }; settle(2000) }

    /** The two other layouts by buttons. */
    private fun layouts(name: String, tag: String, of: One? = null, theme: String? = null) {
        open(tag, of, theme)
        val small = of != null && of.w * 3 < of.h * 4 + 3
        layout(ToolPlans.WALL); save("$name-wall-1")
        val coral = AchievementsUi.shelf!!
        if (small) {
            assertTrue(AchievementsUi.wallIsPage)
            assertEquals("it opens on the first still to earn", coral.earned, AchievementsUi.wallAt)
            key(next); assertEquals(coral.earned + 1, AchievementsUi.wallAt)
            key(up); assertEquals(coral.earned + 1 - AchievementsUi.wallAcross, AchievementsUi.wallAt); save("$name-wall-2")
            val on = AchievementsUi.feat!!.key
            key(a); assertEquals(Zone.List to on, AchievementsUi.zone to AchievementsUi.feat?.key); save("$name-wall-3-list")
            key(b); assertEquals("back on the badge", on, AchievementsUi.feat?.key)
            button(Button.R1); assertEquals("Lantern Bay", AchievementsUi.shelf?.title); save("$name-wall-4-next")
        } else {
            key(down); save("$name-wall-2")
            key(up); key(a); key(down); assertEquals(coral.feats.indexOf(AchievementsUi.feat), AchievementsUi.wallAt); save("$name-wall-3-list")
            key(b)
        }
        layout(ToolPlans.LATEST)
        assertTrue(AchievementsUi.latest)
        save("$name-latest-1")
        val first = AchievementsUi.feat!!
        button(Button.R1); assertEquals("the first of the day before", AchievementsUi.latestDays[1], AchievementsUi.latestAt)
        key(down); save("$name-latest-2")
        val on = AchievementsUi.feat!!
        assertTrue(on.earnedAt <= first.earnedAt)
        key(a); assertEquals(Zone.List to on.key, AchievementsUi.zone to AchievementsUi.feat?.key); save("$name-latest-3-list")
        key(b); assertEquals("back where it was", on.key, AchievementsUi.feat?.key)
        button(Button.Y); pick("layout"); assertEquals(ToolPlans.Achievements, ToolChange.plan); save("$name-change")
        rule.runOnUiThread { ToolChange.b() }; settle()
        // Nobody sees an empty page: with nothing earned the games are there.
        rule.runOnUiThread { GameFeats.extra = set("Star Kite Racing", 0, 31, badges = false) }
        // On its own thread: what it gathers is handed over on the main one, which must not stand waiting for it.
        val gathering = Thread { kotlinx.coroutines.runBlocking { GameFeats.load() } }.apply { start() }
        settle(1500); gathering.join(5000); assertFalse("it was gathered", gathering.isAlive); settle()
        assertFalse(AchievementsUi.latest); save("$name-latest-4-none")
        close()
    }
    @Test fun layoutsEnglish() = layouts("two", "en")
    @Test fun layoutsArabicPaper() = layouts("two-paper", "ar", theme = "paper")
    @Test fun layoutsWide() = layouts("one-169", "en", One(854, 480))
    @Test fun layoutsSmall() = layouts("one-43", "en", One(640, 480))
    @Test fun layoutsSmallLarge() = layouts("one-43-large", "fr", One(569, 427, 1.3f))

    /** A game of two hundred and a page of thousands earned: the wall scrolls with the list. */
    @Test fun layoutsMany() {
        open("en") { many(); GameFeats.extra = GameFeats.extra.filter { it.game != game("Coral Quest").key } + set("Coral Quest", 90, 200); Store.update(game("Coral Quest").key) { it.copy(lastPlayed = now) } }
        layout(ToolPlans.WALL); save("many-wall-1")
        key(a); repeat(60) { rule.runOnUiThread { AchievementsUi.step(1) } }; settle(1500); save("many-wall-2-down"); key(b)
        layout(ToolPlans.LATEST); rule.runOnUiThread { AchievementsUi.step(400) }; settle(1500); save("many-latest")
        close()
    }

    private fun single(name: String, tag: String, of: One, theme: String? = null) {
        open(tag, of, theme)
        save("$name-1")
        button(Button.Y); save("$name-2-menu"); rule.runOnUiThread { ToolMenu.close() }; settle(300)
        key(a); key(down)
        assertEquals(Zone.List, AchievementsUi.zone)
        save("$name-3-list")
        rule.runOnUiThread { AchievementsUi.back(); AchievementsUi.more() }; settle()
        save("$name-4-accounts")
        key(b)
        close()
    }

    @Test fun one169() = single("one-169", "en", One(854, 480))
    @Test fun one43() = single("one-43", "en", One(720, 540))
    /** A 640 by 480 panel as such handhelds have it. */
    @Test fun one640() = single("one-640", "en", One(427, 320, density = 1.5f))
    @Test fun one640Large() = single("one-640-large", "fr", One(427, 320, 1.3f, 1.5f))
    @Test fun one640NoAccount() = noAccount("one-640-no-account", "ar", One(427, 320, density = 1.5f))
    @Test fun one43Arabic() = single("one-43", "ar", One(720, 540))
    @Test fun one43Large() = single("one-43-large", "fr", One(569, 427, 1.3f))
    @Test fun one43Paper() = single("one-43-paper", "ja", One(640, 480), "paper")

    /** Every language on the two screens: the words fit. */
    private fun words(tag: String) { open(tag); save("words-1"); key(a); save("words-2"); close() }
    @Test fun spanish() = words("es")
    @Test fun french() = words("fr")
    @Test fun japanese() = words("ja")
    @Test fun portuguese() = words("pt-BR")
    @Test fun chinese() = words("zh-CN")
}
