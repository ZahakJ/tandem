package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The type Tandem is set in: the Font row with every choice in its own letters, the same pages in each of ours (measured
 * against Tandem's own: nothing more cut or overlapping), and what the share page says. Pictures: <shots>/fonts/. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class FontShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "fonts").apply { mkdirs() } }
    private var top = 1920
    private var bottom = 1240
    private var tall = 1080
    private var dense = 369f / 160f

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    /** The bottom screen alone, and both screens at half size. */
    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        val low = Bitmap.createBitmap(b, top, 0, bottom, tall)
        File(dir, "$name.png").outputStream().use { low.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val both = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        File(dir, "$name-both.png").outputStream().use { both.compress(Bitmap.CompressFormat.PNG, 100, it) }
        low.recycle(); both.recycle(); b.recycle()
    }

    private fun open(layout: String = "grid", tag: String = "en", font: String? = null) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = io.github.zahakj.tandem.data.Look(homeLayout = layout, font = font)) }
        Places.closeAll(); ChoicePicker.close(); StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close()
        IconGrid.openFolder = null; IconGrid.menu = null; Nav.menuFor = null; Nav.groupMenu = false; Nav.search = false
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // The Thor's own density: 1920 px are 832 dp.
            CompositionLocalProvider(LocalDensity provides Density(dense, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { top.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { bottom.toDp() }).height(with(d) { tall.toDp() }).clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    @org.junit.After fun clean() = Store.updateSettings { it.copy(look = io.github.zahakj.tandem.data.Look()) }

    private fun wear(id: String?) { ui { updateLook { it.copy(font = id) } }; settle(2500) }

    private fun row(lang: String) {
        open(tag = lang)
        ui { Studio.show(tab = Studio.Tab.Tune) }; settle(2000)
        ui { Studio.show(spot = "page", knob = "Font") }; settle(2500); save("$lang-board")
        ui { Studio.tapKnob("Font") }; settle(3000); save("$lang-row")
        val n = Fonts.options(null).size
        for (i in 1 until n) { ui { Studio.tapOption(i) }; settle(2500); save("$lang-row-$i") }
        ui { Studio.close() }; settle(1500); ui { if (Studio.leaving) Studio.leaveWith(1) }; settle(1500)
    }

    @Test fun rowEnglish() = row("en")
    @Test fun rowArabic() = row("ar")
    @Test fun rowJapanese() = row("ja")

    /** Settings, the Shop and a home in each font: what is cut or overlaps there and isn't in Nunito. */
    @Test fun fits() {
        open()
        val said = StringBuilder()
        fun faults(font: String?, name: String): Set<String> {
            wear(font)
            val sweep = SpacingSweep(rule, dense, dir)
            for ((where, go) in listOf<Pair<String, () -> Unit>>(
                "home" to { Nav.route = Route.Home }, "settings" to { Nav.route = Route.Settings }, "look" to { Nav.route = Route.ShareLook },
            )) {
                ui { while (Nav.back()) Unit; go() }; settle(2500)
                sweep.sweep(where, false)
                save("fit-$name-$where")
            }
            // The clock goes on between two fonts, and a description too long for its place scrolls by under its edge.
            return sweep.faults.map { it.replace(Regex("\\d{1,2}:\\d{2}"), "time") }.filterNot { it.startsWith("home: ") && it.endsWith(" over \"A small courier with a big map sets out \"") }.toSet()
        }
        val own = faults(null, "nunito")
        var bad = 0
        for ((id, name) in Fonts.all.drop(1).take(5).map { it.id to it.id }) {
            val more = faults(id, name) - own
            said.append("$name: ${more.size}\n").append(more.joinToString("") { "  $it\n" })
            bad += more.count { " over " in it }
        }
        File(dir, "fits.txt").writeText(said.toString())
        assertTrue("words over each other:\n$said", bad == 0)
    }

    private fun hold() {
        ui { Studio.show(tab = Studio.Tab.Tune) }; settle(2000)
        ui { Studio.show(spot = "page", knob = "Font") }; settle(1500)
        ui { Studio.tapKnob("Font") }; settle(1500)
        assertTrue("the row is held", Studio.level == Studio.Level.Adjust && Studio.row()?.en == "Font")
    }

    /** Going along the row by the D-pad, twenty pictures a second: both screens change with the highlight. */
    @Test fun film() {
        val film = File(dir, "film").apply { mkdirs() }
        open()
        hold()
        var n = 0
        fun roll(frames: Int) = repeat(frames) {
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(48); rule.waitForIdle()
            val b = SettingsClarityShot.picture(rule.activity)
            val small = Bitmap.createScaledBitmap(b, 1580, 540, true)
            File(film, "%03d.png".format(n++)).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
            small.recycle(); b.recycle()
        }
        roll(8)
        repeat(6) {
            ui { Studio.onKey(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, true, 0) }; roll(2)
            ui { Studio.onKey(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, false, 0) }; roll(14)
        }
    }

    /** The row on a handheld with one screen. */
    @Test fun oneScreen() {
        SystemPrefs.update { it.copy(singleScreen = true) }
        try {
            open(font = "story")
            hold(); settle(1500); save("one-row")
            ui { Studio.tapOption(3) }; settle(2500); save("one-row-3")
        } finally { SystemPrefs.update { it.copy(singleScreen = false) } }
    }

    @Test fun sharing() {
        open(font = "story")
        ui { Nav.route = Route.ShareLook }; settle(3000); save("share")
    }
}
