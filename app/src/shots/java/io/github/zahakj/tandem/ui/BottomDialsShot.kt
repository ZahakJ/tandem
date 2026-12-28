package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.LookDials
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Whole
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.Power
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.Verdict
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.VerdictKind
import io.github.zahakj.tandem.monitor.Verdicts
import io.github.zahakj.tandem.monitor.ZoneKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The bottom screen's dials side by side: one size and one build in every language, and figures read with their units. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class BottomDialsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scene = mutableStateOf<@androidx.compose.runtime.Composable () -> Unit>({})
    private val mb = 1024L * 1024

    @After fun english() { Lang.choose("en") }

    private fun snap(charging: Boolean, gpu: Int = 41, hot: Float = 53f, watts: Float = 2.6f) = Snapshot(
        at = 1L, access = true, gpuBusy = gpu, cores = List(8) { CoreNow(it, 0.3f, 2_016_000, null, 2_496_000) },
        temps = mapOf(ZoneKind.Cpu to hot), power = Power(watts, charging), battery = 84, mem = MemInfo(11_800 * mb, 6_200 * mb, 900 * mb), fanPct = 28,
        verdict = Verdicts.judge(VerdictIn(false, null)),
    )

    /** Each word on show: what it says without its marks of direction, and its size. */
    private fun words(): Map<String, Float> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
        val out = mutableListOf<TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
        out.firstOrNull()?.layoutInput?.let { bare(it.text.text) to it.style.fontSize.value }
    }.toMap()

    private fun bare(s: String) = s.filterNot { it in '\u2066'..'\u2069' || it == '\u200E' || it == '\u200F' }

    @Test fun dialsSideBySideAreOneSizeAndOneBuild() {
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } }
        val setup = BuiltIn.tuner
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (kind in LookDials.DIAL_KINDS) for (s in listOf(snap(false), snap(true, watts = 19.6f), snap(false, gpu = 100))) {
            Lang.choose(tag)
            val look = BottomLook.of(Whole.of(setup.copy(look = LookDials.set(setup.look!!, LookDials.DIALS, kind))))
            scene.value = {
                CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f)) { TandemTheme {
                    val env = PieceEnv(
                        CompanionInfo("switch/a.nsp", "A game", "Switch", "switch", null, null, null, "tandem", "dev.example.game", 0L), rule.activity, look, 1L, s, null, null,
                        rememberSteadyClock(on = false), emptyList(), emptyList(), false, CompanionLevels(), { false }, {}, says = null,
                    )
                    Box(Modifier.requiredSize(540.dp, 84.dp)) { PieceThumb(Piece("r", Kinds.READINGS, 0, 0, 6, 1, "ring"), env, Modifier.requiredSize(540.dp, 84.dp)) }
                } }
            }
            repeat(3) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            val here = words()
            val gauges = listOf("gpu", "cpu", "heat", "power", "memory", "fan").mapNotNull { reading(it, s, look.t) }
            assertEquals(6, gauges.size)
            val sizes = gauges.map { g -> here[bare(g.value)] ?: throw AssertionError("$tag $kind: ${bare(g.value)} is not in its dial; there are ${here.keys}") }
            assertEquals("$tag $kind: the figures are of different sizes: ${gauges.map { bare(it.value) }.zip(sizes)}", 1, sizes.distinct().size)
            assertTrue("$tag $kind: figures of ${sizes[0]} sp cannot be read", sizes[0] >= 9f)
        }
    }

    /** A game runs meanwhile: a new reading lays out the figures that changed, once each, and nothing else. */
    @Test fun aReadingLaysOutOneFigureADial() {
        rule.mainClock.autoAdvance = false
        val now = mutableStateOf(snap(false))
        for (tag in listOf("en", "ar")) for (kind in LookDials.DIAL_KINDS) {
            Lang.choose(tag); now.value = snap(false)
            val look = BottomLook.of(Whole.of(BuiltIn.tuner.copy(look = LookDials.set(BuiltIn.tuner.look!!, LookDials.DIALS, kind))))
            val show: @androidx.compose.runtime.Composable () -> Unit = {
                CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f)) { TandemTheme {
                    val env = PieceEnv(
                        CompanionInfo("switch/a.nsp", "A game", "Switch", "switch", null, null, null, "tandem", "dev.example.game", 0L), rule.activity, look, 1L, now.value, null, null,
                        rememberSteadyClock(on = false), emptyList(), emptyList(), false, CompanionLevels(), { false }, {}, says = null,
                    )
                    Box(Modifier.requiredSize(540.dp, 84.dp)) { PieceThumb(Piece("r", Kinds.READINGS, 0, 0, 6, 1, "ring"), env, Modifier.requiredSize(540.dp, 84.dp)) }
                } }
            }
            if (tag == "en" && kind == LookDials.DIAL_KINDS.first()) rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } }
            scene.value = show
            repeat(3) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            BottomChecks.on = true
            try {
                val before = BottomChecks.laid; val samples = 20
                for (i in 1..samples) {
                    now.value = snap(false, gpu = 41 + i, hot = 53f + i, watts = 2.6f + i / 10f)
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                    repeat(2) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
                }
                val each = (BottomChecks.laid - before) / samples.toFloat()
                println("$tag $kind: $each layouts a reading")
                assertTrue("$tag $kind: the new readings are not drawn: ${words().keys}", "61%" in words())
                // Three of the six changed.
                assertTrue("$tag $kind: $each texts laid out for each reading", each in 3f..6f)
            } finally { BottomChecks.on = false }
        }
    }

    /** On the charger every kind of dial has its bolt, clear of the figure: pictures to look at, small and large. */
    @Test fun chargingHasItsBolt() {
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } }
        val dir = java.io.File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }
        for (tag in listOf("en", "ar")) {
            Lang.choose(tag)
            scene.value = {
                CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f)) { TandemTheme { androidx.compose.foundation.layout.Column {
                    for ((w, h) in listOf(1 to 1, 2 to 2)) androidx.compose.foundation.layout.Row {
                        for (kind in LookDials.DIAL_KINDS) for (level in if (w == 1) listOf(84, 100) else listOf(100)) {
                            val look = BottomLook.of(Whole.of(BuiltIn.tuner.copy(look = LookDials.set(BuiltIn.tuner.look!!, LookDials.DIALS, kind))))
                            val env = PieceEnv(
                                CompanionInfo("switch/a.nsp", "A game", "Switch", "switch", null, null, null, "tandem", "dev.example.game", 0L), rule.activity, look, 1L, snap(true, watts = 19.6f).copy(battery = level), null, null,
                                rememberSteadyClock(on = false), emptyList(), emptyList(), false, CompanionLevels(), { false }, {}, says = null,
                            )
                            val size = Modifier.requiredSize((66 * w).dp, (66 * h).dp)
                            Box(size) { PieceThumb(Piece("b", Kinds.BATTERY, 0, 0, w, h, "ring"), env, size) }
                        }
                    }
                } } }
            }
            repeat(3) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            assertTrue("84%" in words())
            SettingsClarityShot.picture(rule.activity).let { b -> java.io.File(dir, "bottom-battery-charging-$tag.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
        }
    }

    @Test fun onlyTroubleIsWarm() {
        val t = BottomLook.of(Whole.of(BuiltIn.tuner)).t
        for (what in listOf("gpu", "cpu", "heat", "power", "memory", "fan")) assertEquals(what, t.accent, reading(what, snap(false), t)!!.color)
        assertEquals(t.peach, reading("heat", snap(false, hot = 86f), t)!!.color)
        assertEquals(Tx.s(R.string.widgets_battery_charging), reading("power", snap(true), t)!!.name)
        // Full on the charger: how full, not 0.0 W.
        assertEquals(Tx.s(R.string.widgets_battery) to "84%", reading("power", snap(true, watts = 0f), t)!!.let { it.name to bare(it.value) })
    }

    @Test fun theWordAgreesWithTheGraph() {
        val smooth = Verdict(VerdictKind.Smooth, fps = 60f)
        assertEquals(VerdictKind.Smooth, graphVerdict(smooth, 1).kind)
        assertEquals(VerdictKind.Uneven, graphVerdict(smooth, 5).kind)
        assertEquals(VerdictKind.Thermal, graphVerdict(Verdict(VerdictKind.Thermal), 5).kind)
    }

    /** Where each letter stands on the line, as it is drawn in a right-to-left layout. */
    @Test fun aFigureIsReadBeforeItsUnitInArabic() {
        Lang.choose("ar")
        fun x(line: String, part: String): Float {
            val l = android.text.StaticLayout.Builder.obtain(line, 0, line.length, android.text.TextPaint().apply { textSize = 20f }, 2000)
                .setTextDirection(android.text.TextDirectionHeuristics.RTL).build()
            val at = line.indexOf(part); assertTrue("$part in $line", at >= 0)
            // The box of the letter itself: a cursor's place is ambiguous where the direction turns.
            val box = android.graphics.RectF()
            android.graphics.Path().also { l.getSelectionPath(at, at + 1, it) }.computeBounds(box, true)
            return box.centerX()
        }
        // Arabic units: the figure on the right, its unit to the left of it.
        asOne(Tx.s(R.string.monitor_hub_target_fps, "60")).let { assertTrue(it, x(it, "6") > x(it, "ط")) }
        // Latin ones: as they are written, wherever the text comes from.
        for (s in listOf(Tx.s(R.string.monitor_hz, 60), Tx.s(R.string.monitor_ms, "3.2"), Tx.s(R.string.monitor_watts, "2.6"), asOne("60 fps"), asOne("53°C"), asOne("\u206860\u2069 fps"), Tx.isolate("16 GB"))) {
            val unit = s.first { it.isLetter() }.toString(); val figure = s.first { it.isDigit() }.toString()
            assertTrue(s, x(s, figure) < x(s, unit))
        }
        asOne("LAP 9 / 24").let { assertTrue(it, x(it, "L") < x(it, "9") && x(it, "9") < x(it, "24")) }
        asOne(Tx.s(R.string.monitor_celsius, "53")).let { assertTrue(it, x(it, "3") < x(it, "°")) }
        assertFalse("a plain word is left as it is", asOne("ذكي").contains('\u2068'))
    }
}
