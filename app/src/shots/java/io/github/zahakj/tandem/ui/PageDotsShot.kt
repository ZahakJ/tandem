package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Which page of the icon grid it is: dots for a few pages, a line for many, from the other side in Arabic. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h100dp-land-mdpi", application = android.app.Application::class)
class PageDotsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "pagedots").apply { mkdirs() } }

    @Test fun theLitPartIsWhereYouAre() {
        var pages by mutableStateOf(12); var at by mutableStateOf(0); var rtl by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize().background(Color.Black)) { PageDots(pages, at) }
            }
        }
        fun lit(name: String): Pair<Float, Int> {
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            val b = SettingsClarityShot.picture(rule.activity)
            File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val bright = (0 until b.width).map { x -> (0 until b.height).maxOf { y -> android.graphics.Color.green(b.getPixel(x, y)) } }
            val most = bright.max()
            val on = bright.indices.filter { bright[it] > most * 0.9f }
            val any = bright.indices.filter { bright[it] > 20 }
            assertTrue("$name: off the screen", any.first() > 20 && any.last() < b.width - 20)
            return (on.average().toFloat() / b.width) to on.size
        }
        for (r in listOf(false, true)) {
            rtl = r
            for (n in listOf(12, 13, 74, 240)) {
                pages = n
                val name = "${if (r) "ar" else "en"}-$n"
                at = 0; val first = lit("$name-first").first
                at = n / 2; val middle = lit("$name-middle").first
                at = n - 1; val last = lit("$name-last").first
                assertTrue("$name: $first $middle $last", if (r) first > middle && middle > last else first < middle && middle < last)
                assertEquals("$name: as far from both ends", 1f, first + last, 0.03f)
            }
        }
    }
}
