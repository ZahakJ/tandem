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
import io.github.zahakj.tandem.monitor.MonitorLink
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

    private fun intent(): Intent {
        // Before the activity starts: the language, the setting (Tandem's copy only, no service) and the numbers.
        Lang.choose(tag)
        MonitorLink.settings = MonitorLink.settings.copy(fpsPill = true)
        CompanionStage.set()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        return info.putInto(Intent(ctx, CompanionActivity::class.java))
    }

    private val info by lazy {
        CompanionInfo(
            key = "switch:puddle-hop", title = "Puddle Hop: Lily Pad Rally", system = "Switch", systemId = "switch",
            hero = CompanionStage.hero(dir), box = null, logo = null, mode = face, pkg = "dev.eden.eden_emulator",
            start = CompanionStage.start,
        )
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    @After fun tidy() { CompanionStage.tidy(); MonitorLink.settings = MonitorLink.settings.copy(fpsPill = false) }

    @Test fun shoot() {
        Charge.sample = Charge(64, false)
        CompanionStage.onTestClock(rule, info)
        // Past the entrance (it waits up to 3 s for Tandem's own window), lit as if just touched.
        CompanionStage.settle(rule, 20)
        rule.activity.wake()
        CompanionStage.settle(rule, 10)
        val bmp = SettingsClarityShot.picture(rule.activity)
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
