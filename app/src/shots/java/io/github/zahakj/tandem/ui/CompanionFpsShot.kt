package io.github.zahakj.tandem.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.monitor.CoreNow
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictIn
import io.github.zahakj.tandem.monitor.Verdicts
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The game's bottom-screen companion (ui/CompanionScreen.kt) with Frame rate while playing on: the rate is a tag in the
 * companion's own chrome (beside the battery on Tandem's face, with the pills on the art's), never a window over it.
 * The Thor's bottom screen, 1240×1080 px at 369 dpi, in English and Arabic: one class each, as each needs its own
 * activity. Only with `-Ptandem.shots[=folder]`.
 */
abstract class CompanionFpsShot(private val face: String, private val tag: String) {
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    /** A made-up game's art, written once as a file. */
    private fun hero(): String {
        val w = 1240; val h = 1080
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val sky = android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF7FB7E8.toInt(), 0xFF3E6F8F.toInt(), android.graphics.Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)
        c.drawCircle(900f, 300f, 140f, android.graphics.Paint().apply { color = 0xFFFFE08A.toInt(); isAntiAlias = true })
        c.drawRect(0f, 700f, w.toFloat(), h.toFloat(), android.graphics.Paint().apply { color = 0xFF3E8F86.toInt() })
        val f = File(dir, "art/companion-hero-made-up.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    /** 52 frames a second of 60: under pace, so the tag shows peach. */
    private fun playing(): Snapshot {
        val ms = FloatArray(120) { if (it % 7 == 0) 33.333f else 16.6667f }
        val stats = FrameMath.stats(ms, 16.6667f)!!
        val cores = List(8) { CoreNow(it, 0.3f, 2_496_000, null, null) }
        val v = Verdicts.judge(VerdictIn(true, stats, gpuBusy = 72, gpuMhz = 615, gpuMaxMhz = 719, cores = cores))
        return Snapshot(at = System.currentTimeMillis(), access = true, pkg = "dev.eden.eden_emulator", frames = stats, graph = ms, refreshHz = 60f, cores = cores, verdict = v)
    }

    private fun intent(): Intent {
        // Before the activity starts: the language, the setting (Tandem's copy only, no service) and the numbers.
        Lang.choose(tag)
        MonitorLink.settings = MonitorLink.settings.copy(fpsPill = true)
        MonitorDemo.snap = playing()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = CompanionInfo(
            key = "switch:puddle-hop", title = "Puddle Hop: Lily Pad Rally", system = "Switch", systemId = "switch",
            hero = hero(), box = null, logo = null, mode = face, pkg = "dev.eden.eden_emulator",
            start = System.currentTimeMillis() - 1_260_000,
        )
        return info.putInto(Intent(ctx, CompanionActivity::class.java))
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    @After fun tidy() { MonitorDemo.snap = null; MonitorLink.settings = MonitorLink.settings.copy(fpsPill = false) }

    @Test fun shoot() {
        rule.mainClock.autoAdvance = false
        // Past the entrance (it waits up to 3 s for Tandem's own window), lit as if just touched.
        repeat(20) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        rule.activity.wake()
        repeat(10) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val name = if (face == GameCompanion.TANDEM) "tandem" else "art"
        File(dir, "companion-fps-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionFpsArtEnShot : CompanionFpsShot(GameCompanion.ART, "en")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionFpsArtArShot : CompanionFpsShot(GameCompanion.ART, "ar")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionFpsTandemEnShot : CompanionFpsShot(GameCompanion.TANDEM, "en")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionFpsTandemArShot : CompanionFpsShot(GameCompanion.TANDEM, "ar")
