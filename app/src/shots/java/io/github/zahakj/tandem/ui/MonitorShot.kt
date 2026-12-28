package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.PeanutsFrames
import io.github.zahakj.tandem.monitor.Power
import io.github.zahakj.tandem.monitor.Pressure
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import io.github.zahakj.tandem.monitor.ZoneKind
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Tandem Monitor (ui/MonitorPanel.kt) on made-up numbers: the bottom screen's panel (1080×1240 px, 468×538 dp) for a
 * GPU-bound game with uneven pacing and for one counted by Peanuts+, the mini readout, and System's Monitor tab on the
 * top screen, in English and Arabic. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1080dp-h1240dp-port-mdpi")
class MonitorShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val mb = 1024L * 1024

    @After fun reset() { MonitorDemo.snap = null }

    /** A game aiming at 20 fps on a 60 Hz panel, often held a refresh longer, with its GPU full. */
    private fun gpuBound(): Snapshot {
        val r = Random(7)
        val ms = FloatArray(110) { if (r.nextFloat() < 0.3f) 66.667f else if (r.nextFloat() < 0.04f) 116.7f else 50f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val cores = listOf(0.31f, 0.22f, 0.18f, 0.64f, 0.58f, 0.41f, 0.47f, 0.83f).mapIndexed { i, l ->
            CoreNow(i, l, if (i < 3) 1_555_200 else if (i < 7) 2_496_000 else 3_187_200, null, null)
        }
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 98, gpuMhz = 680, gpuMaxMhz = 719, cores = cores))
        return Snapshot(
            at = 0, access = true, pkg = "dev.eden.eden_emulator", frames = stats, low1 = 9.4f, graph = ms, refreshHz = 60f,
            gpuBusy = 98, gpuMhz = 680, gpuMaxMhz = 719, gpuThermal = 0, cores = cores,
            temps = mapOf(ZoneKind.Cpu to 71.4f, ZoneKind.Gpu to 76.9f, ZoneKind.Skin to 41.2f, ZoneKind.Battery to 35.6f),
            power = Power(7.4f, false), battery = 62, mem = MemInfo(11_800 * mb, 4_200 * mb, 600 * mb, swapTotal = 4_096 * mb, swapFree = 3_000 * mb),
            pressure = Pressure(2f, 0f), fan = 2, thermalStatus = 0, verdict = v, selfPct = 0.21f, shellPct = 0.17f,
        )
    }

    /** Peanuts+ counts 17 new frames a second while the display shows 34 (each frame twice). */
    private fun peanuts(): Snapshot {
        val ms = FloatArray(110) { if (it % 7 == 0) 50f else 33.333f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val p = PeanutsFrames(System.currentTimeMillis(), 17.2f, 34.4f, 30f, 6.1f, 0.14f, 11.8f, "GPU-BOUND")
        val v = Verdicts.judge(VerdictIn(true, stats, gameFps = p.gameFps, gameTarget = p.targetFps, gpuBusy = 97, gpuMhz = 680, gpuMaxMhz = 719, peanutsBottleneck = p.bottleneck))
        return gpuBound().copy(pkg = "dev.nxnative.android.peanuts.plus", frames = stats, graph = ms, peanuts = p, verdict = v)
    }

    /** Peanuts+ with frame generation: 28 real frames a second of 30, 28 made up between them, 56 on screen. */
    private fun frameGen(): Snapshot {
        val ms = FloatArray(120) { if (it % 13 == 0) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val p = PeanutsFrames(System.currentTimeMillis(), 28.1f, 56.2f, 30f, 2.4f, 0.06f, 24.6f, null, generatedFps = 28.1f)
        val v = Verdicts.judge(VerdictIn(true, stats, gameFps = p.realFps, gameTarget = p.targetFps, generatedFps = p.generatedFps, gameOffCadence = p.offCadence, gpuBusy = 84, gpuMhz = 615, gpuMaxMhz = 719, cores = gpuBound().cores))
        return gpuBound().copy(pkg = "dev.nxnative.android.peanuts.plus", frames = stats, graph = ms, peanuts = p, gpuBusy = 84, gpuMhz = 615, verdict = v)
    }

    private fun smooth(): Snapshot {
        val ms = FloatArray(120) { 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        return gpuBound().copy(frames = stats, graph = ms, low1 = 57f, verdict = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 61)))
    }

    /** On pace as a whole, with [late] frames among them that took two refreshes. */
    private fun nearlySmooth(late: Int): Snapshot {
        val ms = FloatArray(170) { if (it > 20 && it % 25 == 0 && it / 25 <= late) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        return gpuBound().copy(frames = stats, graph = ms, low1 = 41f, gpuBusy = 61, verdict = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 61)))
    }

    /** The word over the graph is what its bars show: a single late one raises no alarm, more than one is not smooth. */
    @Test fun bottomLateBars() {
        for (n in listOf(0, 1)) org.junit.Assert.assertEquals(io.github.zahakj.tandem.monitor.VerdictKind.Smooth, verdictSeen(nearlySmooth(n)).kind)
        val s = nearlySmooth(5)
        org.junit.Assert.assertEquals("as a whole", io.github.zahakj.tandem.monitor.VerdictKind.Smooth, s.verdict.kind)
        org.junit.Assert.assertEquals(io.github.zahakj.tandem.monitor.VerdictKind.Uneven, verdictSeen(s).kind)
        org.junit.Assert.assertEquals("made-up frames among them", io.github.zahakj.tandem.monitor.VerdictKind.Smooth, verdictSeen(s.copy(peanuts = frameGen().peanuts)).kind)
        bottom("en", "monitor-late-bars", s)
    }
    @Test fun bottomOneLateBar() = bottom("en", "monitor-one-late-bar", nearlySmooth(1))

    private fun content(screen: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { screen() } }
            }
        }
        repeat(8) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(40)
        }
    }

    private fun shoot(name: String) {
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun bottom(tag: String, name: String, snap: Snapshot, settings: MonitorSettings = MonitorSettings(debug = true)) {
        Lang.choose(tag)
        content { MonitorTheme { MonitorPanel(snap, settings, Modifier.fillMaxSize(), onMini = {}, onClose = {}) } }
        shoot(name)
    }

    @Test fun bottomGpuBound() = bottom("en", "monitor-bottom-en", gpuBound())
    @Test fun bottomGpuBoundArabic() = bottom("ar", "monitor-bottom-ar", gpuBound())
    @Test fun bottomPeanuts() = bottom("en", "monitor-peanuts-en", peanuts())
    @Test fun bottomPeanutsArabic() = bottom("ar", "monitor-peanuts-ar", peanuts())
    @Test fun bottomFrameGen() = bottom("en", "monitor-fg-en", frameGen())
    @Test fun bottomFrameGenArabic() = bottom("ar", "monitor-fg-ar", frameGen())
    @Test fun bottomNoShizuku() = bottom("en", "monitor-no-shizuku-en", Snapshot(access = false, mem = gpuBound().mem, battery = 62, verdict = Verdicts.judge(VerdictIn(false, null))))

    @Test fun mini() {
        Lang.choose("en")
        content {
            Box(Modifier.fillMaxSize().background(Palette.Night)) {
                MonitorTheme { MonitorPanel(smooth(), MonitorSettings(), Modifier.align(Alignment.TopEnd), mini = true, onMini = {}) }
            }
        }
        shoot("monitor-mini-en")
    }

    @Config(qualifiers = "w1920dp-h1080dp-land-mdpi")
    @Test fun systemTab() {
        Lang.choose("en")
        // The tab times Tandem's own frames; the monitor process answers and knows the middle button.
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        MonitorDemo.snap = gpuBound().copy(pkg = ctx.packageName)
        io.github.zahakj.tandem.monitor.MonitorLink::class.java.getDeclaredField("binder").apply { isAccessible = true }
            .set(io.github.zahakj.tandem.monitor.MonitorLink, android.os.Binder())
        io.github.zahakj.tandem.monitor.MonitorPrefs.learnKey(ctx, 290)
        SystemUi.tab = SystemUi.MONITOR
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen() } }
        shoot("system-monitor-en")
    }

    /** The same tab over a bright, busy wallpaper: the middle button's facts and the crash line stay readable. */
    @Config(qualifiers = "w1920dp-h1080dp-land-mdpi")
    @Test fun systemTabBusy() {
        Lang.choose("en")
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        MonitorDemo.snap = gpuBound().copy(pkg = ctx.packageName)
        io.github.zahakj.tandem.monitor.MonitorLink::class.java.getDeclaredField("binder").apply { isAccessible = true }
            .set(io.github.zahakj.tandem.monitor.MonitorLink, android.os.Binder())
        SystemUi.tab = SystemUi.MONITOR
        content { Box(Modifier.fillMaxSize()) { BusyWall(); Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen() } } }
        shoot("system-monitor-busy-en")
    }
}
