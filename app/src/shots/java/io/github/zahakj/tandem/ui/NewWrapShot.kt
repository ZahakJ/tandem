package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import io.github.zahakj.tandem.Libraries

/** New games in their paper on a system's page, the paper coming off, and the page after it. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class NewWrapShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "wrap").apply { mkdirs() }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) {
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); rule.waitForIdle()
            if (it % 6 == 0) Thread.sleep(8)
        }
    }

    private fun picture(name: String) = File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun onTheShelf() = unwraps("shelf", "game:")

    @Test fun onTheGrid() = unwraps("grid", "g:")

    private fun unwraps(view: String, id: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        val lib = Libraries.all!!.maxBy { it.games.size }
        val games = lib.games.sortedBy { it.title }
        Store.updateAll(games.associate { g -> g.key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(playCount = 0) } })
        Store.updateSettings { it.copy(watchFolders = false, welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "shelves", oneRow = null, wrapNew = true, gameViews = mapOf("shelves" to view))) }
        Toasts.message = null
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.System(lib.platform.id)
        FocusMemory.remember(Nav.route.key, id + games[0].key)
        rule.mainClock.autoAdvance = false
        var strip by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f)) {
                Themes.Driver()
                TandemTheme {
                    if (strip) Row(Modifier.fillMaxSize().background(Palette.Night).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (p in listOf(0f, 0.15f, 0.3f, 0.45f, 0.65f, 0.85f)) Box(Modifier.width(118.dp).height(160.dp)) {
                            GameCover(games[0], fill = true)
                            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().clipToBounds()) { wrapping(p, Palette.Lavender, Palette.Butter, still = false) }
                        }
                    }
                    else SwapStage(ScreenSlot.Top) { Box(Modifier.fillMaxSize()) { Main(1) } }
                }
            }
        }
        settle(2500); picture("$view-before")
        // The two after the first are new.
        rule.runOnUiThread { NewWrap.arrived(ctx, Libraries.all!!, Libraries.all!!.flatMap { it.games }.map { it.key }.toSet() - games[1].key - games[2].key, emptySet()) }
        assertEquals(setOf(games[1].key, games[2].key), NewWrap.wrapped)
        settle(600); picture("$view-wrapped")
        // One step along the row, by the D-pad.
        for (down in listOf(true, false)) rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(android.view.KeyEvent(if (down) android.view.KeyEvent.ACTION_DOWN else android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DPAD_RIGHT))
        }
        rule.runOnUiThread { assertEquals("the highlight is on it", games[1].key, FocusMemory.get(Nav.route.key)?.removePrefix(id)) }
        // The grid's is filmed as well, twenty pictures a second.
        if (view == "grid") {
            File(dir, "film").mkdirs()
            repeat(46) { settle(48); picture("film/%03d".format(it)); if (it == 13) picture("$view-opening") }
        } else { settle(650); picture("$view-opening"); settle(1600) }
        picture("$view-open")
        assertFalse("opened for good", games[1].key in NewWrap.wrapped)
        assertTrue("the other one waits", games[2].key in NewWrap.wrapped)
        NewWrap.load(ctx)
        assertEquals("kept", setOf(games[2].key), NewWrap.wrapped)
        if (view != "grid") return
        rule.runOnUiThread { strip = true }
        settle(1200); picture("strip")
    }
}
