package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs

/** Stage while L1 / R1 turn its pages: the art is whole on every frame, and what it says is so from the first one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class StageTurnShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "stageturn").apply { mkdirs() } }
    private val wide = 1920
    private val high = 1080

    private fun frames(n: Int) = repeat(n) {
        rule.mainClock.advanceTimeBy(16)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
        if (it % 6 == 0) Thread.sleep(8)
    }

    private fun press(code: Int) = rule.runOnUiThread {
        for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(KeyEvent(a, code))
    }
    private fun turn() = rule.runOnUiThread { Buttons.press(Button.R1) }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
    /** The home's own nodes, the details beside it left out. */
    private fun nodes() = all(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()).filter { it.boundsInRoot.width > 0f && it.boundsInRoot.left < wide }
    /** Every text on the home and where it is. */
    private fun texts(): List<Pair<String, Rect>> = nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to n.boundsInRoot } }
    private fun says(t: String) = texts().any { it.first == t }

    private fun open(two: Boolean, dock: Boolean = true) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader(kotlinx.coroutines.Dispatchers.Unconfined) }
        Lang.choose("en")
        // One system with a single game.
        Libraries.all = Libraries.all!!.map { if (it.platform.id == "gba") PlatformLibrary(it.platform, it.games.take(1), it.art, it.folders) else it }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "stage", swapScreens = false, kenBurns = false)) }
        HomeStore.updateSettings { it.copy(showDock = dock) }
        ScreenRoles.hasBottom = two
        Toasts.message = null
        io.github.zahakj.tandem.ThisWeek.setOn(false)
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.forget(Route.Home.key); FocusMemory.forget(StageMode.ROUTE)
        for (k in listOf(StageMode.CONTINUE, "s:switch", "s:snes", "s:gba", "s:ps2")) FocusMemory.forget("home:stage:$k")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { wide.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Main(1) } }
                    }
                    if (two) Box(with(d) { Modifier.width(1280.toDp()).fillMaxHeight() }.clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        Snapshot.sendApplyNotifications()
        frames(200)
    }

    private fun picture(name: String? = null): Bitmap {
        val full = SettingsClarityShot.picture(rule.activity)
        val b = Bitmap.createBitmap(full, 0, 0, wide, high)
        if (name != null) File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
        return b
    }

    /** The hardest step from one line of pixels to the next in [rows], as most of the width has it. */
    private fun edge(b: Bitmap, rows: IntRange): Int {
        fun light(p: Int) = (android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p)) / 3
        val xs = 0 until wide step 8
        return rows.maxOf { y -> xs.map { abs(light(b.getPixel(it, y)) - light(b.getPixel(it, y + 1))) }.sorted()[xs.count() / 2] }
    }

    private fun whole(name: String, two: Boolean) {
        open(two)
        press(KeyEvent.KEYCODE_DPAD_UP); press(KeyEvent.KEYCODE_DPAD_DOWN); frames(60)
        val bar = (TopBarHeight.value * 2).toInt()
        val foot = texts().first { it.first.endsWith("games") && it.second.top > high / 2 }.second.bottom.toInt()
        val dock = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == DOCK_TAG }.boundsInRoot.top.toInt()
        val log = StringBuilder("under the bar at $bar, above the dock $foot to $dock\n")
        var worst = 0
        fun look(tag: String, keep: Boolean) {
            val b = picture("$name-$tag".takeIf { keep })
            val top = edge(b, bar - 8..bar + 8); val low = edge(b, foot + 2..dock - 4)
            log.appendLine("$tag: $top under the bar, $low above the dock"); worst = maxOf(worst, top, low)
            b.recycle()
        }
        look("rest", true)
        for (page in 1..2) { turn(); repeat(22) { frames(1); look("turn$page-%02d".format(it), it in setOf(2, 5, 8, 11, 15)) }; frames(100) }
        File(dir, "$name.txt").writeText(log.toString())
        assertTrue("the art is cut off while the page turns:\n$log", worst <= 2)
    }

    @Test fun twoScreens() = whole("two", true)
    @Test fun oneScreen() = whole("one", false)

    /** The page that leaves keeps the game it was on, and the one that comes has its own buttons at once. */
    @Test fun whatItSays() {
        open(true); frames(30)
        turn(); frames(120)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); press(KeyEvent.KEYCODE_DPAD_RIGHT); frames(80)
        fun facts() = texts().map { it.first }.filter { Regex("^(19|20)\\d\\d\\b").containsMatchIn(it) }
        val was = facts()
        assertEquals("one game's facts", 1, was.size)
        // Early in the turn both pages are on the screen: the one that leaves shows the game it was on and no other of its own.
        turn(); frames(2)
        picture("says-leaving").recycle()
        val both = facts()
        val open = ArrayList<Int>()
        repeat(90) { frames(1); if (says("Open") || !says("Play")) open += it + 2; if (it == 30) picture("says-hint").recycle() }
        assertTrue("from $was the turn shows $both; \"Open\" at frames $open", was[0] in both && both.none { it != was[0] && it.endsWith("Switch") } && open.isEmpty())
    }

    @Test fun oneGame() {
        open(true)
        repeat(5) { if (texts().none { t -> t.first.endsWith("· 1 game") }) { turn(); frames(120) } }
        press(KeyEvent.KEYCODE_DPAD_RIGHT); frames(80)
        picture("one-game").recycle()
        val said = texts().map { it.first }
        assertTrue("See all says how many: $said", "1 game" in said && said.none { it.startsWith("All 1") })
    }

    @Test fun noDock() {
        open(true, dock = false); frames(30)
        picture("no-dock").recycle()
        val play = texts().first { it.first == "Play" }.second
        assertTrue("the buttons stand clear of the screen's edge: ${high - play.bottom}", high - play.bottom >= 28f)
    }

    @After fun back() { HomeStore.updateSettings { it.copy(showDock = true) }; ScreenRoles.hasBottom = true }
}
