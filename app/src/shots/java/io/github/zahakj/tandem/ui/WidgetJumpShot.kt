package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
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


/**
 * A widget added from the Y menu of an icon far down a large library: the home stays there, with the highlight on the
 * new widget. It went to the card at the top instead. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class WidgetJumpShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "widgetjump").apply { mkdirs() } }

    private fun frame() {
        rule.mainClock.advanceTimeBy(16)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
    }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) { frame(); if (it % 6 == 0) Thread.sleep(8) }
    }

    private fun picture(name: String) = File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    /** What Android does when the highlighted item goes: the window's focus is cleared, and given to the first thing that takes it. */
    private fun astray() = rule.runOnUiThread {
        if (FocusMemory.holder(Route.Home.key) != null) return@runOnUiThread
        val v = rule.activity.window.decorView.findFocus() ?: rule.activity.window.decorView
        v.clearFocus(); rule.activity.window.decorView.requestFocus()
    }

    /** The home with [more] games besides the made-up ones, scrolled [scroll], and the highlight in slot [at]; how long that took. */
    private fun open(name: String, more: Int, at: Int, scroll: String): Int {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        val libs = Libraries.all.orEmpty()
        Libraries.all = libs.mapIndexed { i, l ->
            if (i > 0) l else io.github.zahakj.tandem.PlatformLibrary(l.platform, l.games + (1..more).map { n -> io.github.zahakj.tandem.Game(l.platform, File("/sdcard/ROMs/${l.platform.id}/Made Up $n.bin"), "Made Up $n", null) }, l.art, l.folders)
        }
        Store.updateSettings {
            it.copy(
                welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true,
                look = it.look.copy(homeLayout = "grid", gridScroll = scroll, gridRows = 4, gridRowsBelow = 4),
            )
        }
        Toasts.message = null
        val games = Libraries.all.orEmpty().flatMap { it.games }.map { "game:${it.key}" }
        IconGridStore.update { IconGridConfig(added = games) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f), LocalLibraryGuest provides true) {
                Box(Modifier.width(with(LocalDensity.current) { 1920.toDp() }).fillMaxHeight().background(Color.Black).clipToBounds()) {
                    Themes.Driver()
                    SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                }
            }
        }
        settle(3000)
        val home = Route.Home.key
        val slots = IconGrid.home!!.slots
        val on = slots[at]
        // From wherever it is, the empty spot after the last tile first: far in both directions.
        val end = gapKey(slots.size)
        rule.runOnUiThread { FocusMemory.remember(home, end); Nav.focusTick++ }
        settle(2500)
        assertTrue("$name: the highlight never got to the end: held by ${FocusMemory.holder(home)}", PageFocus.has(home, end))
        rule.runOnUiThread { FocusMemory.remember(home, on); Nav.focusTick++ }
        var came = 0
        while (came < 10_000 && !(FocusMemory.get(home) == on && PageFocus.has(home, on))) { settle(96); came += 96 }
        assertTrue("$name: the highlight never got to $on: ${FocusMemory.get(home)}, held by ${FocusMemory.holder(home)}", came < 10_000)
        settle(2500)
        return came
    }

    /** The highlight deep in a large library, then each other way to scroll: it stays on its tile, and that in sight. */
    @Test fun anotherWayToScroll() {
        open("turn", 1485, 700, "vertical")
        val home = Route.Home.key
        val on = FocusMemory.get(home)!!
        val bad = StringBuilder()
        for ((i, way) in listOf("horizontal", "vertical", "paged", "vertical", "horizontal", "paged", "horizontal").withIndex()) {
            rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(gridScroll = way)) } }
            repeat(20) { frame(); astray() }
            settle(3000)
            picture("turn-$i-$way")
            val lit = rule.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }
            if (FocusMemory.get(home) != on || FocusMemory.holder(home) != on || lit.size != 1 || lit[0].left < 0f || lit[0].right > 1920f || lit[0].top < 0f || lit[0].bottom > 1080f)
                bad.appendLine("$i $way: remembered ${FocusMemory.get(home)}, held by ${FocusMemory.holder(home)}, at $lit")
        }
        assertTrue("the highlight left $on:\n$bad", bad.isEmpty())
    }

    /** The highlight is on its way to a tile pages away when a button or a finger comes: that ends the wait at once, and does what it always does. */
    private fun pressed(name: String, press: () -> Unit, did: (before: String?, after: String?) -> Boolean) {
        open(name, 1485, 700, "paged")
        val home = Route.Home.key
        val far = gapKey(IconGrid.home!!.slots.size)
        val root = rule.activity.window.decorView
        rule.runOnUiThread { FocusMemory.remember(home, far); FocusMemory.promise(home, far, goes = true) }
        assertTrue("$name: nothing else takes it on the way", !FocusMemory.mayTake(home, "app:*"))
        var before: String? = null
        rule.runOnUiThread { press(); before = FocusMemory.holder(home) }
        assertTrue("$name: the press ended the wait", FocusMemory.mayTake(home, "app:*"))
        settle(1500)
        val lit = rule.onAllNodes(isFocused()).fetchSemanticsNodes().size
        val after = FocusMemory.holder(home)
        assertTrue("$name: from $before to $after, $lit highlighted", lit == 1 && did(before, after) && root.hasFocus())
    }

    /** As MainActivity hands on a key: noted first, a highlight if there is none, then the key itself. */
    @Test fun aButtonOnTheWay() {
        var from: String? = null
        pressed("button", {
            val root = rule.activity.window.decorView
            io.github.zahakj.tandem.Idle.poke()
            FocusCards.rescue(root)
            from = FocusMemory.get(Route.Home.key)
            for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) root.dispatchKeyEvent(android.view.KeyEvent(action, android.view.KeyEvent.KEYCODE_DPAD_LEFT))
        }) { _, after -> after != null && after != from }
    }

    @Test fun aFingerOnTheWay() {
        pressed("finger", {
            val t = android.os.SystemClock.uptimeMillis()
            val e = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, 5f, 5f, 0)
            assertTrue("the touch goes on to the screen", !io.github.zahakj.tandem.Idle.onTouch(e))
            PageFocus.request(Route.Home.key, "app:*")
        }) { _, after -> after == "app:*" }
    }

    /** The widget is added after the icon in slot [at]. */
    private fun add(name: String, more: Int, at: Int, scroll: String) {
        val came = open(name, more, at, scroll)
        val home = Route.Home.key
        val slots = IconGrid.home!!.slots
        val on = slots[at]
        picture("$name-1-before")
        // As the icon's Y menu opens it (IconGrid.kt, "addwidget").
        rule.runOnUiThread { FocusMemory.forget(IconGrid.ADD_ROUTE + ":widgets"); IconGrid.addAt = null; IconGrid.addFrom = at + 1; IconGrid.addFilter = WIDGETS; IconGrid.adding = true }
        settle(1500)
        picture("$name-2-panel")
        // A on the widget that is highlighted.
        rule.onAllNodes(isFocused()).fetchSemanticsNodes().let { assertTrue("one card has the highlight: ${it.size}", it.size == 1) }
        val log = StringBuilder()
        var last = ""
        rule.onNode(isFocused()).performClick()
        repeat(150) { f ->
            frame(); if (f % 6 == 0) Thread.sleep(8)
            if (f < 40 && Layers.top == null) astray()
            val now = "${FocusMemory.get(home)} held ${FocusMemory.holder(home)} tick ${Nav.focusTick}"
            if (now != last) { log.appendLine("$f $now"); last = now }
        }
        picture("$name-3-after")
        val key = IconGrid.home!!.slots.firstOrNull { it.startsWith("widget:") && it !in slots }
        val slot = IconGrid.home!!.slots.indexOf(key)
        File(dir, "$name.txt").writeText("on $on after $came ms, slot $at of ${slots.size}; made $key in slot $slot\n$log")
        assertTrue("a widget was made", key != null)
        val lit = rule.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("$name: the highlight is on ${FocusMemory.get(home)}, not on $key in slot $slot; focus at $lit\n$log", FocusMemory.holder(home) == key && lit.size == 1 && lit[0].left >= 0f && lit[0].bottom <= 1080f)
    }

    @Test fun smallLibrary() = add("small", 0, 6, "vertical")
    @Test fun largeUpAndDown() = add("large-vertical", 1485, 700, "vertical")
    @Test fun largeSideways() = add("large-horizontal", 1485, 700, "horizontal")
    @Test fun largeInPages() = add("large-paged", 1485, 700, "paged")
}
