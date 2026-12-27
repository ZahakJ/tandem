package io.github.zahakj.tandem.ui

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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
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

/** B closes what is on top, one thing a press, and the highlight goes back to the tile a folder was opened from. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class SmallMovesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun open() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid")) }
        Places.closeAll(); StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null; IconGrid.menu = null
        IconGrid.moving = null; IconGrid.selecting = null; Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Nav.focusTick++
        Selection.current = Selected.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private fun press(code: Int) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle()
    }

    private fun b() { ui { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle() }

    @Test fun backWithStartOverAFolder() {
        open()
        val home = Route.Home.key
        ui { FocusMemory.remember(home, "genres"); Nav.focusTick++ }; settle()
        assertEquals("genres", FocusMemory.holder(home))
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("the folder opened", Route.Genres, FolderPopup.route)
        ui { StartMenu.show() }; settle()
        b()
        assertFalse("B closes Start, on top", StartMenu.open)
        assertEquals("the folder stays", Route.Genres, FolderPopup.route)
        // A page inside Start goes back to its first page before that.
        ui { StartMenu.show() }; settle()
        ui { StartMenu.page = "new" }; settle()
        b()
        assertTrue(StartMenu.open); assertNull(StartMenu.page); assertEquals(Route.Genres, FolderPopup.route)
        b()
        assertFalse(StartMenu.open); assertEquals(Route.Genres, FolderPopup.route)
        b()
        assertNull("then the folder", FolderPopup.route)
        assertEquals("back on the tile it was opened from", "genres", FocusMemory.holder(home))
    }
}
