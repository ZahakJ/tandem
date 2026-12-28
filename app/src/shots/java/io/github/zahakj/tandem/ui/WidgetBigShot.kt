package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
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

/** A widget on the grid is as large after something was opened over the home as before (issue #99). Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class WidgetBigShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "widgetbig").apply { mkdirs() } }
    private val home = Route.Home.key
    private val clock = GridWidgets.key("clock-a")
    private var high by mutableStateOf(1080)
    private var wide by mutableStateOf(1920)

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

    private fun look(change: (io.github.zahakj.tandem.data.Look) -> io.github.zahakj.tandem.data.Look) = rule.runOnUiThread { Store.updateSettings { it.copy(look = change(it.look)) } }

    private fun go(key: String) = rule.runOnUiThread { FocusMemory.remember(home, key); Nav.focusTick++ }

    /** How high the clock's own words are drawn, in px: with every scale round them. */
    private fun clockSize(): Float {
        val time = Regex("\\d{1,2}:\\d\\d")
        val all = rule.onAllNodes(SemanticsMatcher("a time") { n -> n.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().any { time.matches(it.text) } }, useUnmergedTree = true).fetchSemanticsNodes()
        return all.map { it.boundsInRoot }.filter { it.top > 90f }.maxOfOrNull { it.height } ?: 0f
    }

    /** What is drawn larger or smaller than it is, by its key: the real scale of every tile and widget in its slot. */
    private fun off(): Map<String, Float> = SwapFx.tiles.toMap().filterValues { it.isAttached }.mapValues { (_, c) ->
        (c.localToRoot(androidx.compose.ui.geometry.Offset(1f, 0f)) - c.localToRoot(androidx.compose.ui.geometry.Offset.Zero)).x
    }.filterValues { kotlin.math.abs(it - 1f) > 0.005f }

    @androidx.compose.runtime.Composable
    private fun stage(slot: ScreenSlot, wide: Int, high: Int) {
        CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f), LocalLibraryGuest provides true) {
            Box(Modifier.width(with(LocalDensity.current) { wide.toDp() }).height(with(LocalDensity.current) { high.toDp() }).background(Color.Black).clipToBounds()) {
                Themes.Driver()
                SwapStage(slot) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
            }
        }
    }

    private fun open() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings {
            it.copy(
                welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true,
                look = it.look.copy(homeLayout = "grid", gridScroll = "horizontal", gridRows = 3, gridRowsBelow = 3, focusScale = 1.3f, oneRow = null),
            )
        }
        Toasts.message = null
        val three = listOf("clock", "storage", "memory")
        WidgetStore.updateWidgets { three.map { Widget("$it-a", it, place = WidgetPlace.Grid) } }
        val keys = three.map { GridWidgets.key("$it-a") }
        IconGridStore.update { IconGridConfig(order = keys + listOf("", "", ""), lanes = 3, added = keys, spans = keys.associateWith { GridSpan(2, 1) }) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent { stage(ScreenSlot.Top, wide, high) }
        settle(1500)
    }

    /** Until nothing has been on its way for a while (a zoom swings a little past its end and back), three seconds at most. */
    private fun rest() {
        Snapshot.sendApplyNotifications()
        var n = 0; var still = 0
        while (n++ < 180 && still < 15) { frame(); if (IconGrid.zooming || off().isNotEmpty()) still = 0 else still++ }
    }

    /**
     * An app has the top screen: the library is drawn a second time, on the bottom screen, while the home on top is
     * stopped (LibraryGuest.kt). Both write what they show in the same places; the one on top comes back as it was.
     */
    @Test fun theLibraryBelowToo() {
        open()
        val told = StringBuilder()
        val bad = ArrayList<String>()
        val scenario = rule.activityRule.scenario
        for (rows in listOf(3, 0)) {
            val below = 3
            look { it.copy(gridRows = rows, gridRowsBelow = below) }; settle(400); go(clock); settle(300); go("app:*"); settle(400); rest()
            val words = clockSize(); val tile = IconGrid.tileDp; val shown = GridScale.shown
            assertTrue("no clock on the home", words > 0f && clock in SwapFx.tiles)
            for (zoom in listOf(false, true)) {
                val frames = 4
                val name = "rows $rows, $below below, zoom $zoom, $frames frames"
                if (zoom) { look { it.copy(gridRows = 2) }; frame() }
                scenario.moveToState(Lifecycle.State.CREATED)
                val lower = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup()
                rule.runOnUiThread { lower.get().setContent { stage(ScreenSlot.Bottom, 1240, 1080) } }
                repeat(frames) { frame() }
                val seen = "${IconGrid.onBottom} ${IconGrid.tileDp}"
                if (zoom) look { it.copy(gridRows = rows) }
                lower.pause().stop().destroy(); frame()
                scenario.moveToState(Lifecycle.State.RESUMED); rest()
                val now = clockSize() / words; val left = off()
                told.appendLine("$name: below it was $seen, back ${IconGrid.onBottom} ${IconGrid.tileDp} (was $tile), the clock x${"%.3f".format(now)}, left $left")
                // What was up last has said how large the icons are; that is the home on top again, and a zoom is its own.
                val own = !IconGrid.onBottom && IconGrid.tileDp == tile && GridScale.shown == shown
                rule.runOnUiThread { IconGrid.zoomTap(1) }; frame()
                val step = Store.settings.look.let { it.gridRows == shown + 1 && it.gridRowsBelow == below }
                told.appendLine("   its own values $own, one more row $step (${Store.settings.look.gridRows}, ${Store.settings.look.gridRowsBelow})")
                look { it.copy(gridRows = rows, gridRowsBelow = below) }; rest()
                if (!own || !step || left.isNotEmpty() || kotlin.math.abs(now - 1f) > 0.01f) { bad += name; picture("two-${bad.size}") }
            }
        }
        File(dir, "two.txt").writeText(told.toString())
        assertTrue("another size after $bad\n$told", bad.isEmpty())
    }
}
