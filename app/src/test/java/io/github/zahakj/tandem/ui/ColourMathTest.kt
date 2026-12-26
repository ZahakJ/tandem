package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.OwnStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/** The colour picker's arithmetic, a status's own colour, which tiles wear a GIF, and where Games view is shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ColourMathTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun aCodeIsThreeOrSixDigitsWithOrWithoutTheHash() {
        assertEquals(0xFFFF8800.toInt(), ColourMath.code("#FF8800")!!.toArgb())
        assertEquals(0xFFFF8800.toInt(), ColourMath.code("ff8800")!!.toArgb())
        assertEquals(0xFFFF8800.toInt(), ColourMath.code("  #f80 ")!!.toArgb())
        assertEquals(0xFF000000.toInt(), ColourMath.code("000")!!.toArgb())
        for (bad in listOf("", "#", "ff88", "ff88001", "gg8800", "#ff 800", "rgb(1,2,3)", "ff8800ff")) assertNull(bad, ColourMath.code(bad))
    }

    @Test fun aColourGoesToItsPointAndBack() {
        for (argb in listOf(0xFF8EECC8, 0xFFFF5DA2, 0xFF3EA8FF, 0xFF000000, 0xFFFFFFFF, 0xFF7F7F7F, 0xFF102030, 0xFFFFE49A)) {
            val c = Color(argb)
            val (x, y, v) = ColourMath.point(c)
            assertTrue("inside the wheel", hypot(x, y) <= 1.0001f)
            val back = ColourMath.color(x, y, v)
            for ((a, b) in listOf(c.red to back.red, c.green to back.green, c.blue to back.blue)) assertTrue("$argb: $a and $b", abs(a - b) < 0.012f)
        }
    }

    @Test fun theWheelIsWhiteInTheMiddleAndPureAtTheRim() {
        assertEquals(Color.White.toArgb(), ColourMath.color(0f, 0f, 1f).toArgb())
        assertEquals(Color.Red.toArgb(), ColourMath.color(1f, 0f, 1f).toArgb())
        assertEquals(Color.Black.toArgb(), ColourMath.color(0.4f, -0.3f, 0f).toArgb())
        // Up on the screen is a quarter of the way round.
        val up = ColourMath.color(0f, -1f, 1f)
        assertTrue(up.green > 0.99f && up.blue < 0.01f)
    }

    @Test fun thePointStaysInTheWheel() {
        val (x, y) = ColourMath.inDisc(3f, 4f)
        assertEquals(1f, hypot(x, y), 0.0001f)
        assertEquals(0.6f, x, 0.0001f)
        assertEquals(0.2f to -0.3f, ColourMath.inDisc(0.2f, -0.3f))
    }

    @Test fun aHeldDPadGathersSpeedAndThenHolds() {
        assertTrue(ColourMath.speed(0f) < ColourMath.speed(0.5f))
        assertTrue(ColourMath.speed(0.5f) < ColourMath.speed(1.1f))
        assertEquals(ColourMath.speed(1.1f), ColourMath.speed(5f), 0.0001f)
        // A press alone is a fine step: more than forty across the wheel.
        assertTrue(ColourMath.NUDGE < 1f / 40f)
    }

    @Test fun aStatusKeepsItsOwnColourAsACode() {
        assertEquals("#1A2B3C", OwnStatus.custom("#1a2b3c"))
        assertEquals("#FFFFFF", OwnStatus.custom("#FFFFFF"))
        // The named colours, and anything Tandem does not know, are not codes.
        for (other in OwnStatus.COLORS + listOf("", "teal", "#12345", "#1234567", "123456", "#GGGGGG")) assertNull(other, OwnStatus.custom(other))
    }

    @Test fun oldAndNewStatusFilesRead() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString(OwnStatus.serializer(), """{"id":"own:a","name":"Dropped","icon":"cross","color":"mint"}""")
        assertEquals("mint", old.tint)
        assertNull(OwnStatus.custom(old.tint))
        val own = OwnStatus("own:b", "Night games", "moon", "#1A2B3C")
        assertEquals(own, json.decodeFromString(OwnStatus.serializer(), json.encodeToString(OwnStatus.serializer(), own)))
    }

    @Test fun whichTilesWearAGif() {
        val gif = tmp.newFile("a.gif"); val png = tmp.newFile("b.png")
        val moves: (File) -> Boolean = { it.extension == "gif" }
        fun file(f: File) = FolderStyle(icon = FolderStyle.ICON_FILE, iconFile = f.path)
        assertFalse("no designs", AnimatedArt.movingIcons(emptyMap(), moves))
        assertFalse("a still picture", AnimatedArt.movingIcons(mapOf("s:snes" to file(png)), moves))
        assertTrue(AnimatedArt.movingIcons(mapOf("s:snes" to file(png), "folder:a" to file(gif)), moves))
        assertFalse("a GIF that is gone", AnimatedArt.movingIcons(mapOf("folder:a" to file(File(tmp.root, "gone.gif"))), moves))
        assertFalse("a GIF kept but not worn", AnimatedArt.movingIcons(mapOf("folder:a" to FolderStyle(icon = FolderStyle.ICON_AUTO, iconFile = gif.path)), moves))
    }

    private fun system(id: String, view: String? = null, hidden: Boolean = false) = HomeFolder("f-$id", id, system = id, view = view, hidden = hidden)

    @Test fun gamesViewIsShownInTheSystemWithTheMostBoxArt() {
        val systems = listOf(Triple("snes", 3, 40), Triple("switch", 12, 15), Triple("gba", 12, 9))
        val folders = listOf("snes", "switch", "gba").associateWith { system(it) }
        val at = StudioPlace.pickSystem(systems, folders) { true }!!
        assertEquals(StudioPlace.How.Folder, at.how)
        // Most box art, and of two alike the one with more games.
        assertEquals("f-switch", at.folder)
    }

    @Test fun aSystemThatKeepsItsOwnViewOrIsHiddenIsPassedOver() {
        val systems = listOf(Triple("switch", 12, 15), Triple("gba", 9, 9), Triple("snes", 3, 40))
        assertEquals("f-gba", StudioPlace.pickSystem(systems, mapOf("switch" to system("switch", view = "shelf"), "gba" to system("gba"), "snes" to system("snes"))) { true }!!.folder)
        assertEquals("f-snes", StudioPlace.pickSystem(systems, mapOf("switch" to system("switch", hidden = true), "gba" to system("gba"), "snes" to system("snes"))) { it.id != "f-gba" }!!.folder)
    }

    @Test fun aSystemWithoutAFolderOfIconsOpensInThePanel() {
        val at = StudioPlace.pickSystem(listOf(Triple("switch", 12, 15), Triple("gba", 9, 9)), mapOf("gba" to system("gba"))) { true }!!
        assertEquals(StudioPlace.How.Popup, at.how)
        assertEquals(Route.System("switch", null), at.route)
    }

    @Test fun withNoGamesNothingStandsIn() {
        assertNull(StudioPlace.pickSystem(emptyList(), emptyMap()) { true })
        assertNull(StudioPlace.pickSystem(listOf(Triple("switch", 0, 0)), emptyMap()) { true })
        assertNull(StudioPlace.pickSystem(listOf(Triple("switch", 4, 4)), mapOf("switch" to system("switch", view = "list"))) { true })
    }

    @Test fun theOptionIsOnlyOfferedWithAGifTile() {
        assertTrue(StudioPlan.offers("Animated icons", StudioPlan.State("grid", gifTiles = true)))
        assertFalse(StudioPlan.offers("Animated icons", StudioPlan.State("grid", gifTiles = false)))
        assertFalse(StudioPlan.offers("Animated icons", StudioPlan.State("carousel", gifTiles = true)))
    }
}
