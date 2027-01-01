package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.RaAccount
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * A page of squares in a game: the trophies follow the sign-in while the page is in view, a game without a picture shows
 * its system, and Close game is quiet until it is pressed. A made-up game. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class BottomSignInShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val w = 1240
    private val h = 1080
    private val density = 369f / 160f
    private var setup by mutableStateOf(BuiltIn.trophies)
    private var info by mutableStateOf<CompanionInfo?>(null)
    private var armed by mutableStateOf(false)
    private lateinit var game: Game

    @Before fun shelf() {
        val ctx = rule.activity
        Lang.init(ctx); Store.init(ctx); HomeStore.init(ctx); RetroAchievements.init(ctx)
        Lang.choose("en")
        val p = Platforms.all(ctx).first { it.id == "snes" }
        game = Game(p, File("/sdcard/ROMs/snes/Coral Quest.sfc"), "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(p, listOf(game), ArtIndex(listOf("snes"), false, emptyList(), File("/none"))))
        val rows = listOf("First light", "Deep water", "No map needed", "Every last shell", "Quiet landing", "Storm chaser").mapIndexed { i, n ->
            """"${i + 1}":{"ID":${i + 1},"Title":"$n","Description":"Deliver letter ${i + 1} before dusk.","Points":5,"BadgeName":"0","DisplayOrder":${i + 1}""" + (if (i == 0) ""","DateEarned":"2026-01-01 10:00:00"""" else "") + "}"
        }
        File(ctx.filesDir, "ra").mkdirs()
        File(ctx.filesDir, "ra/progress-900001.json").writeText("""{"Title":"Coral Quest","NumAchievements":6,"NumAwardedToUser":1,"Achievements":{${rows.joinToString(",")}}}""")
        RetroAchievements.invalidate()
        HomeStore.updateRa { RaAccount(user = "made-up", key = "none", enabled = true, matches = mapOf(game.key to 900001)) }
    }

    @After fun away() { HomeStore.updateRa { RaAccount() }; Libraries.all = null; Lang.choose(Lang.SYSTEM) }

    private fun art(name: String, w: Int, h: Int, color: Long): String = File(dir, "signin-$name.png").also { f ->
        f.outputStream().use { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(color.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    private fun about(pictures: Boolean, system: String = "snes") = CompanionInfo(
        game.key, "Coral Quest", if (system.isEmpty()) "" else "SNES", system,
        if (pictures) art("hero", 640, 360, 0xFF2C6F73) else null, if (pictures) art("box", 300, 400, 0xFFF2B48A) else null, null, "tandem", "dev.example.game", NOW - 600_000,
    )

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(density, 1f)) { TandemTheme {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize((w / density).dp, (h / density).dp)) {
                val whole = Whole.of(setup)
                key(setup.id) {
                    // No sample: the page asks what Tandem has kept, as in a game.
                    val env = PieceEnv(
                        info!!, rule.activity, BottomLook.of(whole), NOW, null, null, null, rememberSteadyClock(on = false), emptyList(), emptyList(),
                        canClose = true, CompanionLevels(), { false }, {}, says = null, armed = armed,
                    )
                    val closes = whole.faces[0].pieces.any(Kinds::closesGame)
                    SquaresPage(whole.faces[0], whole.background, env, stops = 2, at = 1, strip = ({
                        BottomStrip(env.look, listOf(Tx.s(R.string.screens_panel_game), Tx.s(R.string.screens_tab_companion)), 1, close = if (closes) null else ({ CloseChip(env) })) {}
                    }))
                }
            }
        } }
    }

    /** Lets what is read off the main thread arrive, and every fade end. */
    private fun settle() = repeat(12) { Thread.sleep(30); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }

    private fun picture(name: String): Bitmap = Bitmap.createBitmap(SettingsClarityShot.picture(rule.activity), 0, 0, w, h).also { b ->
        File(dir, "signin-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun said(words: String) = rule.onAllNodesWithText(words, useUnmergedTree = true).fetchSemanticsNodes()
    private fun pieces() = rule.onAllNodesWithTag("piece", useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun theTrophiesFollowTheSignIn() {
        rule.mainClock.autoAdvance = false
        info = about(true)
        show(); settle()
        picture("signed-in")
        assertEquals("the next trophy", 1, said("Deep water").size)
        assertEquals("the box beside the list", 4, pieces())
        HomeStore.updateRa { it.copy(enabled = false) }; settle()
        picture("signed-out")
        assertEquals("signed out, no list", 0, said("Deep water").size)
        assertEquals("the art is in the list's place, the box leaves", 3, pieces())
        HomeStore.updateRa { it.copy(enabled = true) }; settle()
        assertEquals("signed in again", 1, said("Deep water").size)
        assertEquals(4, pieces())
    }

    @Test fun aGameWithoutAPicture() {
        rule.mainClock.autoAdvance = false
        fun page(id: String, wide: Int) = Setup(id = id, look = BuiltIn.trophies.look, pages = listOf(Page("$id-1", pieces = listOf(Piece("a", Kinds.TITLE, 0, 0, wide, 1)))))
        setup = page("wide", 6); info = about(false)
        show(); settle(); picture("bare-wide")
        setup = page("one", 1); settle(); picture("bare-one")
        assertEquals("the system's icon needs no words", 0, said("Coral Quest").size)
        info = about(false, system = ""); settle(); picture("bare-one-no-system")
        assertEquals("no picture and no system: the name", 1, said("Coral Quest").size)
    }

    @Test fun closeIsQuietUntilPressed() {
        rule.mainClock.autoAdvance = false
        info = about(true)
        show()
        // How far the chip's ground leans to red, beside the ground of the page itself.
        fun warmth(b: Bitmap, words: String): Int {
            val at = said(words).single().boundsInRoot
            fun lean(x: Int, y: Int) = b.getPixel(x, y).let { (it shr 16 and 0xFF) - (it and 0xFF) }
            return lean(at.left.toInt() + 12, at.center.y.toInt()) - lean(at.left.toInt() - 12, at.center.y.toInt())
        }
        for (s in BuiltIn.setups.filter { s -> s.pages!!.none { it.classic || it.fits } }) {
            setup = s; armed = false; settle()
            val name = s.id.substringAfter('/')
            val quiet = warmth(picture("close-$name"), Tx.s(R.string.screens_comp_close_game))
            armed = true; settle()
            val asks = warmth(picture("close-$name-armed"), Tx.s(R.string.home_live_close_armed))
            assertTrue("$name: $quiet, then $asks", asks > quiet + 8)
            assertTrue("$name is quiet: $quiet", quiet <= 8)
        }
    }

    private companion object { const val NOW = 1_795_000_000_000L }
}
