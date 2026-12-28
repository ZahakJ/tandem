package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.MoveSpec
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.Whole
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
import java.io.File

/**
 * Motion (bottom/Moves.kt, ui/BottomMoves.kt, ui/MotionTab.kt): what the editor keeps and drops, that every move's
 * small film is its own and plays, that a move never holds a press, and the tab in seven languages with no word
 * cut. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class MotionShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val studio = InGameStudio

    private fun fresh() {
        BottomStore.init(File(rule.activity.cacheDir, "motion" + System.nanoTime()).apply { mkdirs() })
        assertTrue(BottomStore.put(BuiltIn.tuner))
        studio.start()
        assertTrue(studio.addPage())
        assertTrue(studio.save())
    }

    @Test fun movesAreADraftUntilSaved() {
        fresh()
        assertFalse(studio.changed)
        val setup = studio.worn.id
        // A move put on and dropped leaves nothing.
        studio.moment = "pages"; studio.putMove(Moves.GLIDE)
        assertTrue(studio.changed)
        assertEquals(Moves.GLIDE, studio.motion.moveFor("pages"))
        studio.drop()
        assertFalse(studio.changed)
        assertEquals(BottomIds.MOVE_CLASSIC, studio.motion.moveFor("pages"))
        // Saved, it is in the setup's file, under the plan's names; the other moments stay today's.
        studio.putMove(Moves.SHUTTER); studio.moment = "off"; studio.putMove(Moves.LIGHTS_OUT)
        assertTrue(studio.save())
        assertEquals(setup, studio.worn.id)
        assertEquals(mapOf("pages" to Moves.SHUTTER, "off" to Moves.LIGHTS_OUT), BottomStore.on().motion!!.moves)
        assertFalse(BottomStore.on().motion!!.soundInGame)
        // Today's move takes the moment out again.
        studio.putMove(BottomIds.MOVE_CLASSIC)
        assertEquals(mapOf("pages" to Moves.SHUTTER), studio.motion.moves)
        studio.drop()

        // A move of one's own: made as a draft, on the moment at once, nothing written.
        studio.moment = "wake"
        assertTrue(studio.openMoveMaker(null))
        val id = studio.moveMaking!!
        assertEquals("own/$id", studio.motion.moveFor("wake"))
        assertTrue(BottomStore.moves().isEmpty())
        studio.moveDial("leaves", "blinds"); studio.moveDial("speed", "snap"); studio.moveDial("pieces", "middle")
        Moves.of(BottomStore.move(id)!!).let { assertEquals("blinds", it.leaves); assertEquals("snap", it.speed); assertEquals("middle", it.pieces) }
        studio.closeMoveMaker()
        studio.drop()
        assertNull(BottomStore.move(id))
        assertFalse(studio.changed)

        // Saved while on a setup: written. Taken off without a name and saved: gone.
        assertTrue(studio.openMoveMaker(null))
        val kept = studio.moveMaking!!
        studio.moveDial("arrives", "rise"); studio.closeMoveMaker()
        assertTrue(studio.save())
        assertEquals(listOf(kept), BottomStore.moves().map { it.id })
        assertEquals("rise", moveToDraw("own/$kept", true, false)!!.arrives)
        studio.moment = "wake"; studio.putMove(Moves.DEAL)
        assertTrue(studio.save())
        assertTrue(BottomStore.moves().isEmpty())

        // Named, it stays on the shelf whether used or not; deleted, a setup that names it plays today's move.
        assertTrue(studio.openMoveMaker(null))
        val named = studio.moveMaking!!
        studio.renameMove(named, "Hop"); studio.closeMoveMaker()
        assertTrue(studio.save())
        assertEquals("Hop", studio.moveName("own/$named"))
        studio.deleteMove(named)
        assertEquals("own/$named", BottomStore.on().motion!!.moveFor("wake"))
        assertEquals(ClassicMove, moveToDraw("own/$named", true, false))
        assertEquals(studio.moveName(BottomIds.MOVE_CLASSIC), studio.moveName("own/$named"))
    }

    @Test fun whatIsDrawnForAMove() {
        // Android's "remove animations": pages just change. Reduce motion: a short fade whatever the move. None: nothing.
        assertNull(moveToDraw(Moves.GLIDE, false, false))
        assertNull(moveToDraw(Moves.NONE, true, false))
        assertEquals(ClassicMove, moveToDraw(Moves.CLAMSHELL, true, true))
        assertEquals(150, Moves.ms(ClassicMove))
        assertEquals("none", ClassicMove.sound)
        assertEquals(Moves.builtIn[Moves.DEAL], moveToDraw(Moves.DEAL, true, false))
    }

    private fun picture(): Bitmap = SettingsClarityShot.picture(rule.activity)

    /** The share of [a]'s pixels that differ clearly from [b]'s, both cut from [all] at 248 by 216. */
    private fun differ(all: Bitmap, a: Int, b: Int): Float {
        var n = 0
        for (y in 0 until 216 step 2) for (x in 0 until 248 step 2) {
            val p = all.getPixel(a * 256 + x, y); val q = all.getPixel(b * 256 + x, y)
            if (kotlin.math.abs(Color(p).red - Color(q).red) + kotlin.math.abs(Color(p).green - Color(q).green) + kotlin.math.abs(Color(p).blue - Color(q).blue) > 0.12f) n++
        }
        return n / (108f * 124f)
    }

    @Test fun everyMovesFilmIsItsOwnAndPlays() {
        fresh()
        val moves = listOf(BottomIds.MOVE_CLASSIC) + Moves.builtIn.keys
        val playing = mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme {
                    Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(960.dp, 120.dp).background(Color.Black)) {
                        Row { for (id in moves) { MovePreview(id, "pages", playing.value, Modifier.size(124.dp, 108.dp)); Box(Modifier.size(4.dp)) } }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(50); rule.waitForIdle()
        val rest = picture()
        File(dir, "motion-films.png").outputStream().use { Bitmap.createBitmap(rest, 0, 0, 1920, 240).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val same = mutableListOf<String>()
        for (a in moves.indices) for (b in a + 1 until moves.size) {
            val d = differ(rest, a, b)
            if (d < 0.08f) same += "${moves[a]} and ${moves[b]} look alike at rest ($d)"
        }
        assertTrue(same.joinToString("\n"), same.isEmpty())
        // Under the highlight each plays: its picture changes, and it comes back round.
        playing.value = true
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(34); rule.waitForIdle()
        rule.mainClock.advanceTimeBy(260); rule.waitForIdle()
        val frames = (0 until 4).map { rule.mainClock.advanceTimeBy(60); rule.waitForIdle(); picture() }
        val still = mutableListOf<String>()
        for (i in moves.indices) {
            var moved = false
            for (f in 1 until frames.size) {
                var n = 0
                for (y in 0 until 216 step 2) for (x in 0 until 248 step 2) if (frames[f].getPixel(i * 256 + x, y) != frames[0].getPixel(i * 256 + x, y)) n++
                if (n > 60) moved = true
            }
            if (!moved) still += moves[i]
        }
        assertTrue("these do not play: $still", still.isEmpty())
    }

    @Test fun aMoveNeverHoldsAPress() {
        val at = mutableIntStateOf(0)
        val spec = mutableStateOf<MoveSpec?>(Moves.builtIn.getValue(Moves.CLAMSHELL))
        var started = 0
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MoveHost(at.intValue, Modifier.size(200.dp), spec = { _, _ -> spec.value }, onStart = { started++ }) { i -> Box(Modifier.fillMaxSize().testTag("page$i")) }
        }
        rule.mainClock.advanceTimeBy(50); rule.waitForIdle()
        fun go(i: Int) { at.intValue = i; rule.waitForIdle(); rule.mainClock.advanceTimeBy(34); rule.waitForIdle() }
        fun there(i: Int) = rule.onAllNodes(hasTestTag("page$i")).fetchSemanticsNodes().size
        assertEquals(1, there(0)); assertEquals(0, started)
        // The next page is there from the first frame of the move, with the old one still leaving.
        go(1)
        assertEquals(1, there(1)); assertEquals(1, there(0))
        // A second change during the move wins at once: the page between is not waited for.
        rule.mainClock.advanceTimeBy(80); rule.waitForIdle()
        go(2)
        assertEquals(1, there(2)); assertEquals(0, there(0))
        // And back to the page that is leaving: it is one page, not two.
        go(1)
        assertEquals(1, there(1))
        // At rest within the limit: one page, nothing left behind.
        rule.mainClock.advanceTimeBy(Moves.MAX_MS.toLong() + 34); rule.waitForIdle()
        assertEquals(1, there(1)); assertEquals(0, there(2)); assertEquals(0, there(0))
        assertEquals(3, started)
        // No move: the page just changes, in one frame.
        spec.value = null
        go(0)
        assertEquals(1, there(0)); assertEquals(0, there(1)); assertEquals(3, started)
    }

    @Test fun aViewJustComeTakesItsPiecesAFewAFrame() {
        val face = mutableIntStateOf(0)
        val counts = HashMap<Int, MutableList<Int>>()
        val inner = ArrayList<Int>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.runtime.key(face.intValue) {
                val f = face.intValue
                Staged {
                    val warm = LocalWarm.current
                    androidx.compose.runtime.SideEffect { counts.getOrPut(f) { mutableListOf() }.let { if (it.lastOrNull() != warm) it += warm } }
                    // The pages inside it never run ahead of the view they are in.
                    MoveHost(0, Modifier.size(200.dp), spec = { _, _ -> null }) {
                        val mine = LocalWarm.current
                        androidx.compose.runtime.SideEffect { if (f == 1 && inner.lastOrNull() != mine) inner += mine }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        face.intValue = 1
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        for (f in listOf(0, 1)) {
            val steps = counts.getValue(f)
            assertTrue("view $f came in $steps", steps.first() in 1..8 && steps.last() == Int.MAX_VALUE && steps.size > 5 && steps.dropLast(1).zipWithNext().all { (x, y) -> y - x in 1..6 })
        }
        assertEquals(counts.getValue(1), inner)
    }

    @Test fun theNeighboursAreGotReadyAFewPiecesAFrame() {
        val at = mutableIntStateOf(1)
        val counts = HashMap<Int, MutableList<Int>>()
        val lives = HashMap<Int, MutableList<Int>>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MoveHost(at.intValue, Modifier.size(200.dp), keep = listOf(at.intValue - 1, at.intValue + 1).filter { it in 0..3 }, spec = { _, _ -> null }) { i ->
                val warm = LocalWarm.current
                androidx.compose.runtime.SideEffect { counts.getOrPut(i) { mutableListOf() }.let { if (it.lastOrNull() != warm) it += warm } }
                val live = LocalLive.current
                androidx.compose.runtime.SideEffect { lives.getOrPut(i) { mutableListOf() }.let { if (it.lastOrNull() != live) it += live } }
                Box(Modifier.fillMaxSize().testTag("page$i"))
            }
        }
        fun there(i: Int) = rule.onAllNodes(hasTestTag("page$i")).fetchSemanticsNodes().size
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
        // At first only the page in view.
        assertEquals(1, there(1)); assertEquals(0, there(0)); assertEquals(0, there(2))
        // At rest the two neighbours come, a few pieces more each frame, never a whole page in one.
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        assertEquals(1, there(0)); assertEquals(1, there(2)); assertEquals(0, there(3))
        for (i in listOf(0, 2)) {
            val steps = counts.getValue(i)
            assertEquals(Int.MAX_VALUE, steps.last())
            assertTrue("page $i came in $steps", steps.size > 20 && steps.dropLast(1).zipWithNext().all { (a, b) -> b - a in 1..4 })
        }
        assertEquals(listOf(Int.MAX_VALUE), counts.getValue(1))
        // Turned to a neighbour: it is whole at once, the page left stays whole, the far one is let go, the new one comes.
        at.intValue = 2
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(34); rule.waitForIdle()
        assertEquals(1, there(2)); assertEquals(1, there(1))
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        assertEquals(0, there(0)); assertEquals(1, there(1)); assertEquals(1, there(2)); assertEquals(1, there(3))
        assertEquals(Int.MAX_VALUE, counts.getValue(1).last())
        // Out of sight a page works nothing out; turned to, its pieces take the readings of now a few a frame; the page
        // left stops at once.
        assertEquals(listOf(0), lives.getValue(0))
        val turned = lives.getValue(2)
        assertEquals(0, turned.first()); assertEquals(Int.MAX_VALUE, turned.last())
        assertTrue("page 2 took the readings in $turned", turned.size > 5 && turned.dropLast(1).zipWithNext().all { (x, y) -> y - x in 1..6 })
        assertEquals(listOf(Int.MAX_VALUE, 0), lives.getValue(1))
    }

    @Test fun keptMovesAreInMyThings() {
        fresh()
        studio.moment = "wake"
        assertTrue(studio.openMoveMaker(null))
        val id = studio.moveMaking!!
        studio.renameMove(id, "Hop"); studio.closeMoveMaker()
        assertTrue(studio.save())
        // Opened from the shelf, the dials come up on the Motion tab.
        studio.tab = 4
        assertTrue(studio.openMoveMaker(id))
        assertEquals(3, studio.tab)
        studio.closeMoveMaker(); studio.drop()
    }

    @Test fun views() {
        val cut = mutableListOf<String>()
        val scene = mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.runtime.key(scene.intValue) {
                CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                    TandemTheme {
                        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(960.dp, 440.dp).background(Color(0xFF14161F))) {
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) { if (studio.mix != null) MixView("ingame") else if (studio.tab == 4) MineTab("ingame") else MotionTab("ingame") }
                        }
                    }
                }
            }
        }
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (what in listOf("moves", "own", "mix", "mine")) {
            Lang.choose(tag)
            fresh()
            // The highlight where it is on opening the tab, whatever an earlier test left.
            FocusMemory.remember("ingame", "motion:moment:pages")
            studio.moment = "pages"; studio.putMove(Moves.GLIDE); studio.moment = "off"; studio.putMove(Moves.LIGHTS_OUT); studio.moment = "wake"
            if (what == "own") { assertTrue(studio.openMoveMaker(null)); studio.renameMove(studio.moveMaking!!, "Hop") }
            if (what == "mix") studio.openMix(studio.worn)
            if (what == "mine") { assertTrue(studio.openMoveMaker(null)); studio.renameMove(studio.moveMaking!!, "Hop"); studio.closeMoveMaker(); studio.tab = 4 }
            scene.intValue++
            repeat(4) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            val ids = (BottomStore.moveDrafts.keys + Whole.of(studio.worn).pages.map { it.id }).filter { it.length >= 5 }
            for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
                val out = mutableListOf<TextLayoutResult>()
                n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
                val r = out.firstOrNull() ?: continue
                val text = r.layoutInput.text.text
                if (ids.any { it in text } || "tandem/" in text || "own/" in text) cut += "$tag $what: an id on the screen: $text"
                var inPage = false; var up = n.parent
                while (up != null) { if (up.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag) && up.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] == "piece") inPage = true; up = up.parent }
                if (inPage) continue
                // A row of cards goes on past the edge; what is in sight must be whole.
                if (n.boundsInRoot.right > 1920f + 1f) continue
                if ((0 until r.lineCount).any { r.isLineEllipsized(it) } || r.size.width == 0 || r.size.height == 0 || r.multiParagraph.height > r.size.height * 1.35f) cut += "$tag $what: $text"
            }
            if (what == "moves" && rule.onAllNodes(hasTestTag("move-preview"), useUnmergedTree = true).fetchSemanticsNodes().size < 4) cut += "$tag: the moves have no films"
            if (tag == "en" || tag == "ar") {
                val all = picture()
                val bmp = Bitmap.createBitmap(all, if (tag == "ar") all.width - 1920 else 0, 0, 1920, 880)
                File(dir, "motion-$what-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            if (what == "mine" && rule.onAllNodes(hasTestTag("move-preview"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) cut += "$tag: a kept move is not in My things"
            studio.closeMoveMaker(); studio.closeMix(); studio.drop(); studio.tab = 0
        }
        Lang.choose("en")
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }
}
