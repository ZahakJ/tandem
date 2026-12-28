package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.pass.AvatarSpec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Plaza at another size: its town and its light are drawn for the same one, also when a name card asked first where somebody stands. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlazaSizeTest {
    private val look = PlazaLook(emptyList())
    private val world = PlazaWorld(5L).apply { sync(AvatarSpec(), listOf("a"), listOf(AvatarSpec()), listOf(false)); focus("a"); arrange() }

    private fun PlazaPainter.at(w: Int, h: Int) = ImageBitmap(w, h).also { b ->
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) { draw(this, world, 0f, 13f, look, still = true) }
    }.asAndroidBitmap()

    @Test fun theTownFollowsTheSizeWithSomebodyHighlighted() {
        val fresh = PlazaPainter().at(640, 360)
        val kept = PlazaPainter()
        val large = kept.at(960, 540)
        assertFalse("the picture is empty", large.sameAs(android.graphics.Bitmap.createBitmap(960, 540, large.config!!)))
        assertTrue("nobody is highlighted", kept.focusAnchor(world, 640f, 360f, FloatArray(4)))
        assertTrue("the town is still painted for the size before", kept.at(640, 360).sameAs(fresh))
    }
}
