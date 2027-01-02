package io.github.zahakj.tandem.data

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.ui.TileFaces
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The frame round the grid's icons: none until chosen, kept by settings and shared looks, and never outside the icon. */
class TileFrameTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    @Test(timeout = 20_000) fun nobodyHasOneUntilItIsChosen() {
        assertEquals(TileFrame.NONE, Look().tileFrame)
        assertEquals("settings from before it", TileFrame.NONE, json.decodeFromString<Look>("""{"gridRoundness":0.3}""").tileFrame)
        assertEquals("a value this Tandem doesn't know", TileFrame.NONE, TileFrame.of("glitter"))
        assertEquals(0f, TileFrame.share("glitter"), 0f)
        assertTrue(TileFrame.share(TileFrame.THIN) in 0.02f..0.05f && TileFrame.share(TileFrame.THICK) >= TileFrame.share(TileFrame.THIN) * 2)
    }

    @Test(timeout = 20_000) fun settingsAndSharedLooksKeepIt() {
        val kept = json.decodeFromString<Settings>(json.encodeToString(Settings(look = Look(tileFrame = TileFrame.THICK))))
        assertEquals(TileFrame.THICK, kept.look.tileFrame)
        val shared = SharedLook.of(Look(tileFrame = TileFrame.THIN), Settings(), ExtrasSettings(), "theme", "theme")
        assertEquals(TileFrame.THIN, shared.sanitized().tileFrame)
        assertNull("nothing but the three", SharedLook(tileFrame = "glitter").sanitized().tileFrame)
    }

    @Test(timeout = 20_000) fun thePictureKeepsTheFramesCurve() {
        assertEquals(12.5f, TileFrame.inner(20f, 7.5f), 0.001f)
        assertEquals("a square icon stays square", 0f, TileFrame.inner(0f, 7.5f), 0f)
    }

    @Test(timeout = 20_000) fun aTileWithoutATileIsReadAsAPlainOneByAnOlderTandem() {
        val free = FolderStyle(shape = FolderStyle.SHAPE_FREE, corners = 0.1f)
        assertEquals(free, free.shapeOnly())
        assertEquals("an older one goes by the grid", 0.1f, free.cornerShare(0.3f), 0f)
    }

    @Test(timeout = 20_000) fun theHighlightedOneWearsItStronger() {
        val own = Color(0xFFE85C3A)
        fun far(a: Color, b: Color) = kotlin.math.abs(a.red - b.red) + kotlin.math.abs(a.green - b.green) + kotlin.math.abs(a.blue - b.blue)
        for ((dark, ground) in listOf(true to Color(0xFF12121C), false to Color(0xFFF6F1E6))) {
            val rest = TileFaces.tone(own, 0f, dark, ground); val lit = TileFaces.tone(own, 1f, dark, ground)
            assertTrue("at rest it stands apart from the picture", far(rest, own) > 0.4f)
            assertTrue("lit it comes nearer", far(lit, own) < far(rest, own) / 2)
        }
    }
}
