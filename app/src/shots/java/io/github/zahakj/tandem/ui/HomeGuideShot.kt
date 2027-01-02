package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import java.io.File
import org.junit.Test
import org.robolectric.annotation.Config

/** For the guide, the README and the site: one big picture above the grid, and the grid framed with its bar in the edge. Only with `-Ptandem.shots`. */
class HomeGuideShot : OneScreenPages() {
    private val into by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "home-guide").apply { mkdirs() } }

    private fun cut(name: String, x: Int, w: Int) = keep(name) { all ->
        val b = Bitmap.createBitmap(all, Math.round(x * dot), 0, Math.round(w * dot), Math.round(size.h * dot))
        File(into, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
    }

    /** A kite on nothing. */
    private fun kite(): String = File(rule.activity.filesDir, "guide-kite.png").apply {
        val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        fun shape(color: Long, vararg at: Float) = c.drawPath(android.graphics.Path().apply { moveTo(at[0], at[1]); for (i in 2 until at.size step 2) lineTo(at[i], at[i + 1]); close() }, android.graphics.Paint(1).apply { this.color = color.toInt() })
        shape(0xFFFFFFFF, 290f, 14f, 490f, 214f, 300f, 500f, 92f, 236f)
        shape(0xFF8E6BE8, 290f, 40f, 300f, 214f, 118f, 238f); shape(0xFFB49BF2, 290f, 40f, 466f, 216f, 300f, 214f)
        shape(0xFF5B3FB0, 118f, 238f, 300f, 214f, 300f, 470f); shape(0xFF7350CF, 466f, 216f, 300f, 214f, 300f, 470f)
        outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
    }.path

    private fun home(across: Int) {
        go("grid", "en", then = {
            Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", gridAcross = across, gridRows = 3, gridRoundness = 0.28f, gridDetails = BigPicture.ID, wallBottom = "weave", wallTop = "weave", tileFrame = "thick", barStyle = "edge", dockStyle = "edge", barButtons = "line")) }
        }) { }
        rule.runOnUiThread {
            io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(continueCard = false) }
            val games = listOf("Comet Courier", "Coral Quest", "Echo Shrine", "Lantern Bay", "Pocket Orchard", "Rocket Rally", "Star Kite Racing").map { "game:" + game(it).key }
            IconGridStore.update {
                it.copy(
                    folders = listOf(HomeFolder("mine", "Rainy days", games.take(4))), added = games,
                    order = listOf(games[0], games[1], "folder:mine", games[2], games[3], "s:gba", games[4], games[5], games[6], "s:snes", "s:switch"),
                    styles = mapOf("s:gba" to FolderStyle(icon = FolderStyle.ICON_FILE, iconFile = kite(), shape = FolderStyle.SHAPE_FREE)),
                )
            }
        }
        settle(1500)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "game:" + game("Comet Courier").key); Nav.focusTick++ }
        settle(2500)
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun guideTwo() {
        size = Size(800, 450); other = Size(517, 450); swap = true
        open(); home(4)
        cut("big-picture", 0, size.w); cut("big-picture-bottom", size.w, other!!.w)
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun guideOne() {
        size = Size(800, 450)
        open(); home(6)
        cut("screen-edge", 0, size.w)
    }
}
