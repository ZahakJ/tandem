package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.DeviceState
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.Hub
import io.github.zahakj.tandem.monitor.HubHost
import io.github.zahakj.tandem.monitor.HubSection
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.NowPlaying
import io.github.zahakj.tandem.monitor.Power
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.Spot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import io.github.zahakj.tandem.monitor.ZoneKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * Tandem's panel (ui/MonitorHub.kt), what the Thor's middle button opens, on the bottom screen (1240×1080 px, about
 * 538×468 dp): Home while a game plays and with none, then each section, in English and Arabic. Made-up numbers and
 * switches. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1240dp-h1080dp-land-mdpi")
class MonitorHubShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val mb = 1024L * 1024

    private val host = object : HubHost {
        override fun close() = Unit
        override fun watch() = Unit
    }

    private val thor = DeviceState(
        perf = 1, fan = 4, hz = 60, rates = listOf(60, 120), focus = 0, style = 1, bypass = false, vibrate = true, led = true,
        landscape = false, screens = 0, wifi = true, bluetooth = false, brightness = 11, volume = 9, maxVolume = 15, canWrite = true,
        bottomBrightness = 9, bottomVolume = 7,
    )


    private val at1742: Long = Calendar.getInstance().apply { set(2026, 10, 28, 17, 42, 0) }.timeInMillis

    private fun playing(): Snapshot {
        val ms = FloatArray(120) { if (it % 9 == 0) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val cores = List(8) { CoreNow(it, if (it == 7) 0.71f else 0.3f, 2_496_000, null, null) }
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = cores))
        return Snapshot(
            at = at1742, access = true, pkg = "dev.eden.eden_emulator", frames = stats, low1 = 41f, graph = ms, refreshHz = 60f,
            gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = cores, temps = mapOf(ZoneKind.Cpu to 47f, ZoneKind.Gpu to 45f),
            power = Power(6.2f, false), battery = 84, mem = MemInfo(11_800 * mb, 6_200 * mb, 900 * mb), fanPct = 53, verdict = v,
        )
    }

    private fun idle() = playing().copy(frames = null, graph = FloatArray(0), low1 = null, pkg = null, temps = mapOf(ZoneKind.Cpu to 41f), gpuMhz = 305, power = Power(2.1f, false), verdict = Verdicts.judge(VerdictIn(true, null)))

    /** A made-up cover (a pond at dusk, lily pads and a frog), written once as a file like Tandem's art. */
    private val cover: String by lazy {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        fun paint(color: Long) = android.graphics.Paint().apply { this.color = color.toInt(); isAntiAlias = true }
        val sky = android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 150f, 0xFF7FB7E8.toInt(), 0xFFF2C9A0.toInt(), android.graphics.Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, 256f, 150f, sky)
        c.drawCircle(190f, 70f, 30f, paint(0xFFFFE08A))
        c.drawRect(0f, 140f, 256f, 256f, paint(0xFF3E8F86))
        c.drawOval(android.graphics.RectF(-40f, 120f, 120f, 170f), paint(0xFF5FAE6E))
        c.drawOval(android.graphics.RectF(140f, 125f, 300f, 165f), paint(0xFF4E9E60))
        for ((x, y, r) in listOf(Triple(70f, 200f, 34f), Triple(175f, 222f, 26f), Triple(205f, 175f, 18f))) {
            c.drawCircle(x, y, r, paint(0xFF8FD18A))
            c.drawArc(android.graphics.RectF(x - r, y - r, x + r, y + r), -20f, 40f, true, paint(0xFF3E8F86))
        }
        // The frog on the big pad.
        c.drawOval(android.graphics.RectF(48f, 168f, 96f, 202f), paint(0xFF63C46A))
        for (ex in listOf(58f, 84f)) { c.drawCircle(ex, 168f, 9f, paint(0xFF63C46A)); c.drawCircle(ex, 167f, 5f, paint(0xFFFFFFFF)); c.drawCircle(ex + 1f, 168f, 2.5f, paint(0xFF1E2A4A)) }
        c.drawCircle(64f, 190f, 3f, paint(0xFFF4A3A8)); c.drawCircle(80f, 190f, 3f, paint(0xFFF4A3A8))
        val file = File(dir, "cover-made-up.png")
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.path
    }

    private fun game() = NowPlaying("Puddle Hop: Lily Pad Rally", cover, "dev.eden.eden_emulator", at1742 - 350_000, 0)

    private fun hot(): Snapshot {
        val ms = FloatArray(110) { if (it % 4 == 0) 66.667f else 50f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 98, gpuMhz = 680, gpuMaxMhz = 719, thermalStatus = 3))
        return playing().copy(frames = stats, graph = ms, low1 = 14f, temps = mapOf(ZoneKind.Cpu to 84f, ZoneKind.Gpu to 88f), gpuBusy = 98, gpuMhz = 680, power = Power(9.8f, false), verdict = v)
    }

    /** The reading the monitor would hold for [snap] ([stale]: frames stopped after it). */
    private fun readout(snap: Snapshot, stale: Boolean = false): io.github.zahakj.tandem.monitor.Readout? {
        val h = io.github.zahakj.tandem.monitor.ReadoutHold()
        val live = snap.frames != null || snap.peanuts != null
        val r = h.next(snap, live)
        return if (stale) h.next(false, null, null, null, snap.pkg, snap.at + 5_000) else r
    }

    private fun shoot(name: String, tag: String, snap: Snapshot, section: HubSection, spot: Spot, now: NowPlaying? = null, stale: Boolean = false) {
        Lang.choose(tag)
        val hub = Hub(ApplicationProvider.getApplicationContext(), host)
        hub.preview(thor, section, spot, now?.let { (it.pkg ?: "") to it.title })
        val r = readout(snap, stale)
        val shown = if (stale) snap.copy(frames = null, graph = FloatArray(0), stale = true) else snap
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { MonitorTheme { MonitorHub(hub, shown, MonitorSettings(), null, playing = now, readout = r) } } }
            }
        }
        repeat(6) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "hub-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun homeCool() = shoot("home-cool", "en", playing(), HubSection.Home, Spot(0, 0), game())
    @Test fun homeCoolArabic() = shoot("home-cool", "ar", playing(), HubSection.Home, Spot(0, 0), game())
    @Test fun homeHot() = shoot("home-hot", "en", hot(), HubSection.Home, Spot(0, 0), game())
    @Test fun homeHotArabic() = shoot("home-hot", "ar", hot(), HubSection.Home, Spot(0, 0), game())
    @Test fun homeIdle() = shoot("home-idle", "en", idle(), HubSection.Home, Spot(0, 0))
    @Test fun homeIdleArabic() = shoot("home-idle", "ar", idle(), HubSection.Home, Spot(0, 0))
    /** On its charger: the bolt beside the number, on the card and in the last line. */
    @Test fun homeCharging() = shoot("home-charging", "en", idle().copy(power = Power(2.1f, true)), HubSection.Home, Spot(0, 0))
    @Test fun homeChargingArabic() = shoot("home-charging", "ar", idle().copy(power = Power(2.1f, true)), HubSection.Home, Spot(0, 0))
    @Test fun homeChargingPlaying() = shoot("home-charging-playing", "en", playing().copy(power = Power(6.2f, true)), HubSection.Home, Spot(0, 0), game())
    /** A Peanuts+ game: it counts its own frames (26 of 30) while the display shows 52. */
    private fun peanuts(): Snapshot {
        val p = io.github.zahakj.tandem.monitor.PeanutsFrames(System.currentTimeMillis(), 26.4f, 52.8f, 30f, 3.2f, 0.08f, 22.5f, null)
        val base = playing()
        val v = Verdicts.judge(VerdictIn(true, base.frames, gameFps = p.gameFps, gameTarget = p.targetFps, gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = base.cores))
        return base.copy(pkg = "dev.nxnative.android.peanuts.plus", peanuts = p, verdict = v)
    }

    /** Peanuts+ with frame generation: 28 real frames of 30, 28 made up between them, 56 on screen. */
    private fun frameGen(): Snapshot {
        val ms = FloatArray(120) { if (it % 13 == 0) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val p = io.github.zahakj.tandem.monitor.PeanutsFrames(System.currentTimeMillis(), 28.1f, 56.2f, 30f, 2.4f, 0.06f, 24.6f, null, generatedFps = 28.1f)
        val base = playing()
        val v = Verdicts.judge(VerdictIn(true, stats, gameFps = p.realFps, gameTarget = p.targetFps, generatedFps = p.generatedFps, gameOffCadence = p.offCadence, gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = base.cores))
        return base.copy(pkg = "dev.nxnative.android.peanuts.plus", frames = stats, graph = ms, peanuts = p, verdict = v)
    }

    @Test fun homeFrameGen() = shoot("home-fg", "en", frameGen(), HubSection.Home, Spot(0, 0), game().copy(pkg = "dev.nxnative.android.peanuts.plus"))
    @Test fun homeFrameGenArabic() = shoot("home-fg", "ar", frameGen(), HubSection.Home, Spot(0, 0), game().copy(pkg = "dev.nxnative.android.peanuts.plus"))

    @Test fun homePeanutsArabic() = shoot("home-peanuts", "ar", peanuts(), HubSection.Home, Spot(0, 0), game().copy(pkg = "dev.nxnative.android.peanuts.plus"))
    @Test fun controls() =shoot("controls", "en", playing(), HubSection.Controls, Spot(1, 0))
    @Test fun controlsArabic() = shoot("controls", "ar", playing(), HubSection.Controls, Spot(1, 0))
    @Test fun homeStale() = shoot("home-stale", "en", playing(), HubSection.Home, Spot(1, 1), game(), stale = true)
    @Test fun homeStaleArabic() = shoot("home-stale", "ar", playing(), HubSection.Home, Spot(1, 1), game(), stale = true)
    /** The game hands its frames over without Shizuku or root (GameFeed): no GPU load, its GPU time instead. */
    @Test fun homeNoShell() = shoot("home-noshell", "en", peanuts().let { it.copy(access = false, via = Snapshot.VIA_GAME, gpuBusy = null, gpuMhz = null, peanuts = it.peanuts!!.copy(gpuMs = 18.6f)) }, HubSection.Home, Spot(0, 0), game().copy(pkg = "dev.nxnative.android.peanuts.plus"))
    /** Nothing to time at all: no shell, and an app that hands nothing over. */
    @Test fun homeNothing() = shoot("home-nothing", "en", playing().copy(access = false, frames = null, graph = FloatArray(0), gpuBusy = null, gpuMhz = null, verdict = Verdicts.judge(VerdictIn(false, null))), HubSection.Home, Spot(0, 0), game())
}
