package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.ExtrasSettings
import io.github.zahakj.tandem.data.FontIds
import io.github.zahakj.tandem.data.Ids
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.SharedLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The fonts Tandem can be set in, and what becomes of a name it doesn't know. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FontsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** Every weight in one font after the other, as the page shows them: none may keep the weight its file starts with. */
    @Test fun `each font has its weights, whichever was loaded before`() {
        val names = Fonts.all.take(6)
        fun width(family: FontFamily, w: Int): Float {
            val face = createFontFamilyResolver(ctx).resolve(family, FontWeight(w)).value as Typeface
            return Paint().apply { textSize = 200f; typeface = face }.measureText("Resume the game HAMBURG")
        }
        for (w in listOf(400, 600, 700, 800, 900)) for (f in names) {
            val font = (f.family as FontListFontFamily).fonts.first { it.weight.weight == w } as Weighted
            val alone = Paint().apply { textSize = 200f; typeface = ctx.resources.getFont(font.file); fontVariationSettings = "'wght' ${font.drawn}" }.measureText("Resume the game HAMBURG")
            assertEquals("${f.id} at $w", alone, width(f.family, w), 0.5f)
        }
        // And they do differ: the test would say nothing of a font of one weight.
        assertTrue(width(names[0].family, 900) > width(names[0].family, 400) + 5f)
        assertTrue(width(names[3].family, 900) != width(names[3].family, 400))
    }

    @Test fun `every choice can be named in a shared look`() = assertEquals(Fonts.all.map { it.id }, Ids.font.toList())

    /** A look or a backup from elsewhere may say anything: Tandem's own font is on, and the row says so. */
    @Test fun `a font Tandem doesn't have is Tandem's own`() {
        for (id in listOf("comic", "own:0123456789abcdef:story", "../../font.ttf", "/sdcard/font.ttf", "", " ")) {
            assertSame(id, Nunito, Fonts.family(id))
            assertEquals(id, FontIds.TANDEM, Fonts.picked(id, null))
            assertEquals(id, Fonts.name(null), Fonts.name(id))
            assertNull(id, SharedLook(font = id).sanitized().font)
        }
    }

    @Test fun `a shared look names one of ours or leaves it to the theme`() {
        fun shared(font: String?) = SharedLook.of(Look(font = font), Settings(), ExtrasSettings(), "theme", "theme")
        assertEquals("story", shared("story").applyTo(Look(font = "pixel")).font)
        assertNull(shared(null).applyTo(Look(font = "pixel")).font)
        assertEquals(FontIds.THEME, shared("comic").font)
        // A file that says nothing of it (older Tandems), or something unknown, leaves the player's.
        assertEquals("pixel", SharedLook().applyTo(Look(font = "pixel")).font)
        assertEquals("pixel", SharedLook(font = "comic").sanitized().applyTo(Look(font = "pixel")).font)
    }
}
