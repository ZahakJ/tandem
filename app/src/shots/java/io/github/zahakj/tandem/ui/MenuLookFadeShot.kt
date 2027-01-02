package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.MonitorLink
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Menu look row in Settings as its value changes: its picture goes from one look to the next and never darker than both. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class MenuLookFadeShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun light(p: Int) = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10f

    private fun film(tag: String, alone: Boolean) {
        val stage = FolderStage(rule, "menu-look-$tag")
        val was = MonitorLink.settings
        try {
            stage.open("grid", alone = alone)
            val page = Route.SettingsPage("controls/middle")
            rule.runOnUiThread {
                IconGrid.openFolder = null
                MonitorLink.settings = was.copy(menu = true)
                FocusMemory.remember(page.key, rowKey("Menu over the game", "Menu look"))
                Nav.goNow(page)
            }
            stage.settle(3000)
            org.junit.Assert.assertEquals("the highlight is on the row", "Menu over the game/Menu look", FocusMemory.get(page.key))
            fun wear(look: String) = rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(overGame = it.look.overGame.copy(look = look))) } }
            // Each look at rest, soon after it is chosen: left alone, the picture goes on to the other looks by itself.
            val rest = listOf(OverGame.CARD, OverGame.BAR, OverGame.SIDE).associateWith { l -> wear(l); stage.settle(900); stage.look("rest-$l") }
            fun change(from: String, to: String, name: String) {
                wear(from); stage.settle(900)
                val a = rest.getValue(from); val b = rest.getValue(to)
                // Where the two looks differ, on the panel beside the rows.
                val at = ArrayList<Int>()
                for (y in 190 until 480 step 2) for (x in 600 until 940 step 2) if (kotlin.math.abs(light(a.getPixel(x, y)) - light(b.getPixel(x, y))) > 25f) at += y * a.width + x
                fun mean(m: Bitmap) = at.sumOf { light(m.getPixel(it % m.width, it / m.width)).toDouble() } / at.size
                assertTrue("the picture changes: ${at.size}", at.size > 500)
                wear(to)
                var darkest = 255.0; var between = 0
                val low = minOf(mean(a), mean(b)); val high = maxOf(mean(a), mean(b))
                repeat(40) { n ->
                    stage.settle(16, 16)
                    val f = stage.look("$name/%02d".format(n)); val m = mean(f); f.recycle()
                    darkest = minOf(darkest, m); if (m > low + 2 && m < high - 2) between++
                }
                println("$tag $name: rest $low to $high, darkest $darkest, $between frames between")
                assertTrue("never darker than both: $darkest under $low", darkest > low - 3)
            }
            change(OverGame.CARD, OverGame.BAR, "card-to-bar")
            change(OverGame.SIDE, OverGame.BAR, "side-to-bar")
        } finally {
            MonitorLink.settings = was
            stage.close()
        }
    }

    @Test fun onTwoScreens() = film("two", false)
    @Test fun onOneScreen() = film("one", true)
}
