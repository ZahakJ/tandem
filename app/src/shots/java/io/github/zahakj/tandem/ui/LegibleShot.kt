package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import io.github.zahakj.tandem.Lang
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Text that used to vanish on a theme pack's bright, busy wallpaper (Legible.kt), drawn over [BusyWall] at the Thor's
 * top-screen size: the Achievements tab's sign-in prompt and an empty page, in English and Arabic. Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class LegibleShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private fun shoot(tag: String, name: String, screen: @androidx.compose.runtime.Composable () -> Unit) {
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { BusyWall(); Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { screen() } } }
            }
        }
        repeat(10) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(40)
        }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun achievementsSignIn() = shoot("en", "legible-achievements-en") { AchievementsTab() }
    @Test fun achievementsSignInArabic() = shoot("ar", "legible-achievements-ar") { AchievementsTab() }
    @Test fun emptyPage() = shoot("en", "legible-empty-en") {
        EmptyNote(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.stats_sessions_empty), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.stats_sessions_see_overview), Modifier, modifier = Modifier.fillMaxSize()) {}
    }
}
