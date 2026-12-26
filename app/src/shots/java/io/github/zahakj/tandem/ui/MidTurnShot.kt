package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Both screens in the middle of a move, one press and five quick ones, on the homes whose words and art cross-fade. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3200dp-h1080dp-land-mdpi")
class MidTurnShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "midturn").apply { mkdirs() } }

    private fun frame() {
        rule.mainClock.advanceTimeBy(16)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        Bitmap.createScaledBitmap(b, 1600, 540, true).let { s -> File(dir, "$name.png").outputStream().use { s.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        b.recycle()
    }

    private fun press(code: Int) = rule.runOnUiThread {
        for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(KeyEvent(a, code))
    }

    private fun walk(name: String, layout: String, swap: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader(kotlinx.coroutines.Dispatchers.Unconfined) }
        Store.updateSettings {
            it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = layout, gridRows = 2, swapScreens = swap))
        }
        Toasts.message = null
        io.github.zahakj.tandem.ThisWeek.setOn(false)
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home; FocusMemory.forget(Route.Home.key)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (swap) BottomContent() else Main(1) } }
                    }
                    Box(with(d) { Modifier.width(1280.toDp()).fillMaxHeight() }.clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swap) Main(1) else BottomContent() } } }
                }
            }
        }
        Snapshot.sendApplyNotifications()
        repeat(200) { frame(); if (it % 6 == 0) Thread.sleep(25) }
        val log = StringBuilder()
        fun step(tag: String, frames: Int, keep: Set<Int>) = repeat(frames) { f -> frame(); if (f in keep) { save("$name-$tag-%02d".format(f)); log.appendLine("$tag $f ${FocusMemory.get(Route.Home.key)}") } }
        press(KeyEvent.KEYCODE_DPAD_RIGHT); step("one", 60, setOf(1, 4, 7, 10, 14, 20, 59))
        repeat(5) { i -> press(KeyEvent.KEYCODE_DPAD_RIGHT); step("quick$i", 5, setOf(1, 4)) }
        press(KeyEvent.KEYCODE_DPAD_LEFT); step("back", 60, setOf(2, 6, 12, 59))
        File(dir, "$name.txt").writeText(log.toString())
    }

    @Test fun header() = walk("header", "grid", true)
    @Test fun details() = walk("details", "grid", false)
    @Test fun stage() = walk("stage", "stage", false)
    @Test fun carousel() = walk("carousel", "carousel", false)
}
