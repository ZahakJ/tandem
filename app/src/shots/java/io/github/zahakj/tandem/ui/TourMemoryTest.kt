package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** What the homes hold at rest, what every page adds while it is open, and what is left of it back on the home. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class TourMemoryTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out by lazy { File(File(System.getProperty("tandem.shots") ?: "build/shots", "tour").apply { mkdirs() }, "held.txt") }

    @After fun over() {
        rule.runOnUiThread { PictureStage.show(rule.activity, "settings-home", "en") }
        settle(1000)
        while (Nav.back()) Unit
        SettingsClarityShot.fresh()
        Store.updateSettings { io.github.zahakj.tandem.data.Settings() }
        IconGridStore.update { IconGridConfig() }
    }

    private fun settle(ms: Int, real: Long = 10) {
        repeat(ms / 100) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(real)
        }
    }

    private fun start() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        PictureStage.prepare(ctx, roms = Library.romsDir)
        Libraries.all = Library.scan(Platforms.load(ctx))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize()) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(4000)
    }

    /** The pictures of a frame are made as it is drawn: one whole picture, then what is held. */
    private fun held(title: String): HeldNow {
        SettingsClarityShot.picture(rule.activity).recycle()
        return HeldNow(rule.activity.window.decorView).also { h -> h.said(title).let { println(it); out.appendText(it) } }
    }

    private fun show(page: String) {
        // The guide's stage knows nothing of What's new: it would stand under every page after it.
        rule.runOnUiThread { if (page != "whatsnew") io.github.zahakj.tandem.ui.whatsnew.WhatsNew.close(); PictureStage.show(rule.activity, page, "en") }
        settle(5000, 20)
    }

    private fun rested() { rule.runOnUiThread { Badges.rest() }; settle(300) }

    @Test fun homes() {
        start()
        for (layout in listOf("shelves", "grid", "carousel", "list", "console", "orbit", "spotlight", "stage", "prism")) {
            Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }
            settle(5000, 20)
            val h = held("home $layout")
            assertEquals("$layout: boxes of homes put away are still held by ${h.leftoversBy}", 0, h.leftovers)
        }
    }

    /** What Achievements reads goes again once the home rests: little more than before is held beside what the screens show. */
    @Test fun achievementsGoAgain() {
        start()
        show("home-carousel"); settle(3000, 20); rested()
        val before = held("before achievements")
        show("achievements-long"); settle(2000, 20)
        val open = held("in achievements")
        show("home-carousel"); settle(3000, 20)
        held("achievements left")
        rested()
        val after = held("achievements left, at rest")
        assertTrue("achievements showed nothing", open.pictures.size > before.pictures.size + 10)
        val kept = after.sum(after.beside) - before.sum(before.beside)
        assertTrue("%.2f MB stayed".format(kept), kept < 1.3)
    }

    private fun store() = coil.Coil.imageLoader(rule.activity).memoryCache!!
    private fun covers() = store().keys.filter { it.key.startsWith("cover:") }.toSet()
    private fun press(code: Int) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.dispatchKeyEvent(KeyEvent(now, now, a, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(500)
    }

    /** The covers read ahead of the highlight outlive a page, a change made in Settings and the rest after them: none is read only as it comes up. */
    @Test fun coversAreThereAfterAPage() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        start()
        val games = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        IconGridStore.update { IconGridConfig(order = games, added = games) }
        show("home-grid")
        rule.runOnUiThread { Nav.goNow(Route.Settings) }; settle(2000, 20)
        // The home makes itself anew under the page, with covers of another size.
        Store.updateSettings { it.copy(look = it.look.copy(gridScroll = "vertical", gridAcross = 4)) }
        settle(2000, 20)
        rule.runOnUiThread { Nav.back(); FocusMemory.remember(Route.Home.key, games.first()); Nav.focusTick++ }
        settle(5000, 20)
        assertEquals(Route.Home, Nav.route)
        rested()
        val had = covers()
        assertTrue("no covers at all", had.size > 4)
        val seen = LinkedHashSet<String?>()
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_DOWN); seen += FocusMemory.get(Route.Home.key) }
        assertTrue("the highlight went nowhere: $seen", seen.size >= 3)
        assertEquals("read only as they came up, over $seen", emptySet<Any>(), covers() - had)
        // And it would have been seen: without them the same way back reads them again.
        rule.runOnUiThread { covers().forEach { store().remove(it) } }
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_UP) }
        assertTrue("nothing is ever read again", covers().isNotEmpty())
    }

    /** A page of achievements beside a game keeps its badges when the store lets go of them. */
    @Test fun badgesInSightStay() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        PictureStage.prepare(ctx, roms = Library.romsDir)
        while (Nav.back()) Unit
        Nav.route = Route.Home
        val urls = (1..6).map { MadeFeats.badge(ctx, 9000 + it) }
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Row { for (u in urls) FeatBadge(u, true, androidx.compose.ui.unit.Dp(64f)) } } }
        for (i in 0 until 100) { settle(100, 20); if (urls.all { Badges.of(it) != null } && !Badges.underway) break }
        assertTrue("they never came", urls.all { Badges.of(it) != null })
        settle(300)
        val was = SettingsClarityShot.picture(rule.activity)
        rule.runOnUiThread { Badges.forgetMemory() }
        assertTrue("the store kept them", urls.all { Badges.of(it) == null })
        // Another one comes in: every badge in sight is made again.
        val told = Badges.arrived
        Badges.want(listOf(MadeFeats.badge(ctx, 9100)))
        for (i in 0 until 100) { settle(100, 20); if (Badges.arrived != told) break }
        assertTrue("no news came", Badges.arrived != told)
        settle(300)
        assertTrue("a badge turned into a cup", was.sameAs(SettingsClarityShot.picture(rule.activity)))
    }

    @Test fun tour() {
        start()
        show("home-carousel"); settle(3000, 20)
        held("home before")
        for (p in listOf("start", "search", "settings-home", "settings-cards", "studio", "studio-setups", "systems", "system-page", "game-menu", "game-edit", "handbook-home", "achievements-long", "play-next",
            "journal", "journal-year", "playpage-story", "gallery", "shop", "ingame", "whatsnew", "scrape")) {
            show(p)
            held(p)
        }
        show("home-carousel"); settle(10000, 20)
        held("home after")
        rested()
        held("home after, at rest")
    }
}
