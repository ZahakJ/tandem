package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A folder left open on the icon grid while another layout is on: L1 and R1 page that layout, and on one screen a page opened from it has its buttons at the foot. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class LeftFolderPagesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val stage by lazy { FolderStage(rule, "left-folder-pages") }

    /** [layout] is put on with the grid's folder still open. */
    private fun leave(layout: String, alone: Boolean = false) {
        stage.open("grid", alone = alone)
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }; Nav.focusTick++ }
        stage.settle(4000)
        assertEquals("the folder is still there for the grid", stage.id, IconGrid.openFolder)
    }

    private fun press(b: Button) { rule.runOnUiThread { Buttons.press(b) }; stage.settle(600) }

    @Test fun shouldersSortTheLibrary() {
        leave("list")
        val was = Store.settings.sort
        press(Button.R1)
        val next = Store.settings.sort
        press(Button.L1)
        val back = Store.settings.sort
        stage.close()
        assertNotEquals("R1 takes the next order", was, next)
        assertEquals("L1 goes back", was, back)
    }

    @Test fun shouldersTurnTheStage() {
        leave("stage")
        val was = Selection.current
        press(Button.R1)
        stage.look("stage-after-r1")
        val next = Selection.current
        stage.close()
        assertNotEquals("R1 turns the page", was, next)
    }

    /** How much of the foot's strip is as bright as a hint's sign. */
    private fun ink(b: Bitmap): Int = (494 until 538).sumOf { y -> (0 until 960).count { x -> val p = b.getPixel(x, y); minOf(p shr 16 and 255, p shr 8 and 255, p and 255) > 170 } }

    private fun foot(layout: String) {
        leave(layout, alone = true)
        // The home has its buttons in its corners; the foot is that of the pages opened from it.
        rule.runOnUiThread { Nav.goNow(Route.SettingsPage("library/sort")) }
        stage.settle(3000)
        assertEquals("the folder is still there for the grid", stage.id, IconGrid.openFolder)
        val left = ink(stage.look("$layout-one-folder-left-open"))
        rule.runOnUiThread { IconGrid.openFolder = null }
        stage.settle(3000)
        val none = ink(stage.look("$layout-one-no-folder"))
        stage.close()
        assertTrue("the foot says its buttons: $none", none > 150)
        assertTrue("and as many with the folder left open: $left of $none", left > none * 0.8f)
    }

    @Test fun footOfAPageFromTheLibrary() = foot("list")
    @Test fun footOfAPageFromSpotlight() = foot("spotlight")
}
