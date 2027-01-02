package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.hasTestTag
import io.github.zahakj.tandem.data.Store

/** A folder left open on the icon grid while another layout is tried: the details say only what the home doesn't. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class LeftFolderHintsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val stage by lazy { FolderStage(rule, "left-folder") }

    /** What the details' row takes, in px across: nothing when it has nothing to say. */
    private fun row() = rule.onAllNodes(hasTestTag("hint-pill")).fetchSemanticsNodes().filter { it.boundsInRoot.left >= 960f }.sumOf { it.boundsInRoot.width.toDouble() }

    private fun left(layout: String) {
        stage.open("grid")
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) } }
        stage.settle(4000)
        stage.look("$layout-folder-left-open")
        assertEquals("the folder is still there for the grid", stage.id, IconGrid.openFolder)
        val left = row()
        // The same home with no folder open.
        rule.runOnUiThread { IconGrid.openFolder = null }
        stage.settle(3000)
        stage.look("$layout-no-folder")
        val none = row()
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "grid")) } }
        stage.close()
        assertEquals("the buttons under the details are those of the home alone", none, left, 2.0)
    }

    @Test fun onSpotlight() = left("spotlight")
    @Test fun onStage() = left("stage")
}
