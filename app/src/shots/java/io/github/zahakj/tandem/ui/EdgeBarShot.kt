package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.graphics.asImageBitmap
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The icon grid's bar in the screen's edge beside the floating one: both edges, themes, sizes and the highlight on it. Only with `-Ptandem.shots`. */
class EdgeBarShot : OneScreenPages() {
    private fun look(f: (Look) -> Look) = rule.runOnUiThread { Store.updateSettings { it.copy(look = f(it.look)) } }
    private val edge: (Look) -> Look = { it.copy(barStyle = "edge", dockStyle = "edge", barButtons = "line") }
    private val plain: (Look) -> Look = { it.copy(barStyle = "floating", dockStyle = "bar", barButtons = "colourful", dockAutoHide = false) }

    private fun home(theme: String, lang: String = "en", wall: String = "theme", with: (Look) -> Look) {
        go("grid", lang, then = {
            val w = if (wall == "theme") wall else "file:" + WordsOnArt.art(File(rule.activity.filesDir, "walls").apply { mkdirs() }, wall).path
            Store.updateSettings { it.copy(look = with(plain(it.look)).copy(theme = theme, gridAcross = 6, wallTop = w)) }
        }) { }
        settle(800)
    }

    private fun light(id: String) { rule.runOnUiThread { Selection.current = Selected.Bar(id); TopBarFocus.returnTo = id; Nav.focusTick++ }; settle(900) }

    private fun press(code: Int) { pressed(code, 4); settle(700) }

    private fun show(name: String) = shoot(name)

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        for (theme in listOf("pastel-night", "paper")) {
            home(theme) { it }; show("$theme floating")
            home(theme, with = edge); show("$theme edge")
            light("achievements"); show("$theme edge, lit")
        }
        for (wall in listOf("flames", "pale")) { home(if (wall == "pale") "pastel-night" else "paper", wall = wall, with = edge); show("edge over $wall") }
        home("pastel-night") { edge(it).copy(barButtons = "colourful") }; show("edge, colorful"); light("journal"); show("edge, colorful, lit")
        sheetOut("edge-two")
        look(plain)
    }

    @Test(timeout = 600_000) fun oneScreen() {
        size = Size(854, 480)
        open()
        home("pastel-night") { it }; show("floating")
        home("pastel-night", with = edge); show("edge")
        // The keys are what they were: down from the grid to the dock, up and back, and up to the tools.
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        var steps = 0
        while (FocusMemory.get(Route.Home.key)?.startsWith("app:") != true && steps++ < 6) press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("the dock takes the highlight", FocusMemory.get(Route.Home.key)?.startsWith("app:") == true)
        show("edge, on the dock")
        press(KeyEvent.KEYCODE_DPAD_UP)
        assertTrue("and gives it back", FocusMemory.get(Route.Home.key)?.startsWith("app:") != true)
        steps = 0
        while (Selection.current !is Selected.Bar && steps++ < 6) press(KeyEvent.KEYCODE_DPAD_UP)
        assertTrue("the tools take it", Selection.current is Selected.Bar)
        show("edge, on the tools")
        home("pastel-night") { edge(it).copy(dockAutoHide = true) }; show("edge, tucked away")
        for (lang in listOf("en", "ar")) for (s in listOf(Size(854, 480), Size(640, 480), Size(569, 427, 1.3f))) {
            size = s
            home(if (lang == "ar") "paper" else "pastel-night", lang, with = edge); show("$lang $s edge")
        }
        size = Size(854, 480)
        for ((spot, knob) in listOf("topbar" to "Bar style", "topbar" to "Bar buttons", "dock" to "Dock style")) {
            go("grid", "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) { Studio.show(spot = spot, knob = knob) }
            rule.runOnUiThread { Studio.tapKnob(knob) }; settle(2000); show("choice $knob")
            rule.runOnUiThread { Studio.close() }; settle(800)
        }
        sheetOut("edge-one")
        look(plain)
        assertEquals("floating", Store.settings.look.barStyle)
    }

    /** What the edge holds can be more, less or nothing: a long dock between the corners, no hints, no dock, no tools, an icon in the hand. */
    @Test(timeout = 600_000) fun corners() {
        size = Size(640, 480)
        open()
        fun dock(apps: Int, shown: Boolean = true) = rule.runOnUiThread { io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(showDock = shown, dock = BuiltInApps.all.take(apps).map { a -> a.key }) } }
        fun with(name: String, more: (Look) -> Look = { it }) { home("paper") { more(edge(it).copy(dockCount = 8, cornerButtons = true, systemBar = true)) }; show(name) }
        for (n in listOf(5, 6, 7, 8)) { dock(n); with("${n + 1} icons") }
        // No line down the side of the screen: the corner is one colour out to its first pixel.
        shoot("side") { b ->
            val y = Math.round(size.h * dot) - Math.round(20 * dot)
            for (x in listOf(0 to 6, Math.round(size.w * dot) - 1 to Math.round(size.w * dot) - 7)) assertEquals("at ${x.first}", b.getPixel(x.second, y), b.getPixel(x.first, y))
        }
        with("hints off") { it.copy(cornerButtons = false) }
        dock(8, shown = false); with("no dock"); with("no dock, no hints") { it.copy(cornerButtons = false) }
        dock(4); with("no tools") { it.copy(systemBar = false) }
        with("at rest")
        val key = IconGrid.dataKeys().first { it.startsWith("s:") }
        rule.runOnUiThread { pickUp(key, null, IconGrid.dataKeys()) }; settle(900); show("icon in the hand")
        assertTrue("an icon is in the hand", IconGrid.moving != null)
        rule.runOnUiThread { IconGrid.moving = null }; settle(900); show("put down")
        // Large text beside the tools.
        size = Size(569, 427, 1.3f); with("large text")
        size = Size(854, 480); dock(5)
        go("grid", "en", then = { Store.updateSettings { it.copy(look = edge(it.look).copy(theme = "paper")) } }) { Studio.show(spot = "dock", knob = "Dock style") }
        show("beside the Studio")
        rule.runOnUiThread { Studio.close() }; settle(800)
        sheetOut("edge-corners")
        look(plain)
    }

    private fun IconGrid.dataKeys(): List<String> = menuData!!.second

    /** X with two screens, frame by frame: the edge leaves one foot and comes in at the other. */
    @Test(timeout = 120_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun swapFilm() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        home("paper", with = edge)
        // No hardware buffers here, so no picture of a layer: the window's stands in for it, with the wallpaper in it.
        val left = SettingsClarityShot.picture(rule.activity).let { Bitmap.createBitmap(it, 0, 0, Math.round(size.w * dot), Math.round(size.h * dot)) }.asImageBitmap()
        SwapFx.capturers[ScreenSlot.Top] = { left }
        // The swap goes by the window's own frames: one for each picture, not all of them at once.
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        rule.runOnUiThread { SwapFx.swap { swap = true; Store.updateSettings { it.copy(look = it.look.copy(swapScreens = true)) } } }
        var taken = false
        for (n in 0 until 66) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS)
            // Not waitForIdle: with the frames held that waits for the next one for ever.
            rule.mainClock.advanceTimeBy(16)
            taken = taken || SwapFx.shots.any { it?.pieces?.any { p -> p.kind == 3 } == true }
            keep("edge/swap/%03d".format(n))
        }
        org.robolectric.shadows.ShadowChoreographer.setPaused(false)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(1))
        settle(1200); show("swapped"); sheetOut("edge-swapped")
        rule.runOnUiThread { swap = false; Store.updateSettings { it.copy(look = plain(it.look).copy(swapScreens = false)) } }
        assertTrue("the edge was a piece of the picture that left", taken)
    }

    /** Frame by frame at 60 a second: into the tools and along them, down to the dock and along it. */
    @Test(timeout = 600_000) fun film() {
        size = Size(854, 480)
        open()
        home("pastel-night", with = edge)
        var n = 0
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP))
            pressed(k, 20) { keep("edge/film/%03d".format(n++)) }
        look(plain)
    }
}
