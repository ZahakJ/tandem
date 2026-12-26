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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Make it yours on the bottom screen at the size a handheld shows it: the Thor's 1240 x 1080 beside its top screen,
 * pixel for pixel. A picture of each tab and of the pickers that matter most, in `studio-look/`. Only with
 * `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class StudioLookShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "studio-look").apply { mkdirs() } }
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

    private fun open(layout: String = "grid", tag: String = "en") {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = io.github.zahakj.tandem.data.Look(homeLayout = layout)) }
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

    private fun key(code: Int) {
        ui { Studio.onKey(code, true, 0) }; settle(200)
        ui { Studio.onKey(code, false, 0) }; settle(200)
    }

    /** No piece of the deck with [tag] runs past the bottom screen or is cut by its neighbour. */
    private fun whole(tag: String, where: String) {
        val boxes = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }
        for (b in boxes) assertTrue("$where: a $tag is cut (${b.left}..${b.right} of $top..${top + bottom})", b.left >= top && b.right <= top + bottom + 0.5f)
    }

    private fun tour(lang: String, pre: String = "") {
        val tag = pre + lang
        open(tag = lang)
        ui { Studio.show(tab = Studio.Tab.Discover) }; settle(3000); save("$tag-discover"); whole("deck-rail", "discover"); whole("deck-thumb", "discover")
        // The top screen follows the card the D-pad rests on.
        val before = SettingsClarityShot.picture(rule.activity)
        ui { Studio.show(tab = Studio.Tab.Discover, card = "theme:oled") }; settle(2500)
        // Towards Coral, whichever way the language reads.
        key(if (lang == "ar") android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT); settle(4000)
        key(if (lang == "ar") android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT); settle(4000)
        key(if (lang == "ar") android.view.KeyEvent.KEYCODE_DPAD_RIGHT else android.view.KeyEvent.KEYCODE_DPAD_LEFT); settle(4000)
        org.junit.Assert.assertNotNull("no card is tried on after the D-pad rested", Studio.trying)
        save("$tag-themes")
        val after = SettingsClarityShot.picture(rule.activity)
        var changed = 0
        for (y in 0 until before.height step 8) for (x in 0 until top step 8) if (before.getPixel(x, y) != after.getPixel(x, y)) changed++
        before.recycle(); after.recycle()
        assertTrue("the top screen did not follow the theme in focus ($changed)", changed > 400)
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(spot = "tiles", knob = "Icon art") }; settle(2500); save("$tag-board"); whole("deck-knob", "board")
        ui { Studio.tapKnob("Icon art") }; settle(3000); save("$tag-icon-art"); whole("deck-thumb", "icon art")
        for (i in 1..4) { ui { Studio.tapOption(i) }; settle(2500); save("$tag-icon-art-$i") }
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(spot = "tiles", knob = "Icon roundness") }; settle(1500)
        ui { Studio.tapKnob("Icon roundness") }; settle(2500); save("$tag-dial")
        // A number shows the thing itself, large, over a slim scale: never bars alone.
        fun tall(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag(t), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.height ?: 0f
        assertTrue("$tag: Icon roundness has no picture of the tiles on its stage", tall("dial-picture") > 0f)
        assertTrue("$tag: the scale (${tall("dial-scale")} px) is not slim under the picture (${tall("dial-picture")} px)", tall("dial-scale") > 0f && tall("dial-picture") > tall("dial-scale") * 8)
        ui { Studio.tapDial(1) }; settle(1500); save("$tag-dial-rounder")
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(spot = "screens", knob = "Top screen") }; settle(2000)
        ui { Studio.tapKnob("Top screen") }; settle(3000); save("$tag-top-screen")
        ui { Studio.tapB() }; settle(1500)
        ui { Studio.show(tab = Studio.Tab.Setups) }; settle(3000); save("$tag-setups"); whole("deck-knob", "setups")
        ui { Studio.show(tab = Studio.Tab.Tune) }; settle(2500); save("$tag-tune")
        ui { Studio.show(tab = Studio.Tab.Share) }; settle(2500); save("$tag-share")
        ui { Studio.show(tab = Studio.Tab.Parts) }; settle(2500); save("$tag-parts")
        ui { Studio.close() }; settle(1500); ui { if (Studio.leaving) Studio.leaveWith(1) }; settle(1500)
    }

    /** A lower, wider second screen (1280 x 960): the same pages, nothing cut. */
    @Test fun lowerScreen() = lower("en")
    @Test fun lowerScreenFrench() = lower("fr")
    private fun lower(lang: String) { top = 1880; bottom = 1280; tall = 960; dense = 2.25f; tour(lang, "low-") }

    @Test fun english() = tour("en")
    @Test fun arabic() = tour("ar")
    @Test fun french() = tour("fr")
    @Test fun japanese() = tour("ja")

}
