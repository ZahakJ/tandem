package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtFrame
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Adjusting a picture (ArtFraming.kt) in Tandem itself, both screens side by side: from a game's Art page with R2,
 * the D-pad, the stick, the shoulders and a finger, kept, left and undone. Pictures: <shots>/framing/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class ArtFramingShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "framing").apply { mkdirs() } }
    private lateinit var game: Game
    private lateinit var wide: File
    private lateinit var small: File

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(15) }
    }

    private fun picture(save: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun start(lang: String, swapped: Boolean = false, one: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "grid", accent = null, swapScreens = swapped)) }
        IconGridStore.update { it.copy(styles = emptyMap()) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        ArtFraming.cancel()
        while (Nav.back()) Unit
        Nav.route = Route.Home
        game = Libraries.games.first { it.meta.hero != null }
        wide = File(ShotArt.draw(File(dir, "art/wide.png").apply { parentFile!!.mkdirs() }, 2560, 1000, ShotArt.Kind.Key, ShotArt.Tint(0xFF2A1B55.toInt(), 0xFF5BC8EF.toInt()), "STAR DRIFT", 11))
        small = File(ShotArt.draw(File(dir, "art/small.png").apply { parentFile!!.mkdirs() }, 640, 300, ShotArt.Kind.Key, ShotArt.Tint(0xFF2B1B5E.toInt(), 0xFFFF9A5B.toInt()), "STAR DRIFT", 3))
        wide.copyTo(File(wallpaperDir.apply { mkdirs() }, "Star Drift.png"), overwrite = true)
        for (g in Libraries.games) Store.update(g.key) { it.copy(topFrames = null, bottomFrames = null, topArt = null, bottomArt = null) }
        Store.updateSettings { it.copy(look = it.look.copy(wallTop = "theme", wallBottom = "theme", wallFrames = emptyMap())) }
        Store.update(game.key) { it.copy(hero = wide.path, screenshot = small.path, topFrames = null, bottomFrames = null, topArt = null, bottomArt = null) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (swapped) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (!one) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swapped) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun key(code: Int, down: Boolean, repeat: Int = 0) = rule.runOnUiThread { assertTrue("the key is the editor's", ArtFraming.onKey(code, down, repeat)) }
    private fun tap(code: Int) { key(code, true); key(code, false) }
    private fun hold(code: Int, ms: Int) { key(code, true); settle(ms); key(code, false); settle(400) }
    private fun shoulder(code: Int, ms: Int) {
        rule.runOnUiThread { ArtFraming.onShoulder(code, true, 0) }; settle(ms)
        rule.runOnUiThread { ArtFraming.onShoulder(code, false, 0) }; settle(500)
    }

    /** The Art page of [s], its picture's R2. */
    private fun adjust(s: ArtScreen) {
        rule.runOnUiThread { GameEditor.edit(game); GameEditor.section = GameEditSection.Art; ScreenArtUi.openScreen(game, s) }
        settle(3000)
        assertNotNull("the Art page offers it", ArtFraming.offered)
        // The other screen still shows the game under "R2 Adjust": many shades, not one flat ground.
        val b = SettingsClarityShot.picture(rule.activity)
        val shades = HashSet<Int>()
        for (x in b.width * 2 / 3 until b.width - 8 step 7) for (y in 8 until b.height * 3 / 4 step 7) shades += b.getPixel(x, y)
        b.recycle()
        assertTrue("the bottom screen is one flat colour while Adjust is offered (${shades.size} shades)", shades.size > 40)
    }

    private fun editor(lang: String) {
        start(lang)
        for (s in ArtScreen.entries) {
            adjust(s)
            picture("page-${s.name.lowercase()}-$lang")
            rule.runOnUiThread { Buttons.press(Button.R2) }
            settle(2500)
            assertTrue(ArtFraming.open)
            picture("open-${s.name.lowercase()}-$lang")
            shoulder(KeyEvent.KEYCODE_BUTTON_R1, 700)
            hold(KeyEvent.KEYCODE_DPAD_LEFT, 500)
            settle(1500)
            picture("moved-${s.name.lowercase()}-$lang")
            shoulder(KeyEvent.KEYCODE_BUTTON_L1, 4000)
            settle(1000)
            picture("whole-${s.name.lowercase()}-$lang")
            tap(KeyEvent.KEYCODE_BUTTON_B)
            settle(800)
            assertFalse(ArtFraming.open)
            assertNull("B changes nothing", Libraries.byKey(game.key)!!.meta.let { it.topFrames ?: it.bottomFrames })
            rule.runOnUiThread { GameEditor.close() }
            settle(600)
        }
    }

    @Test fun english() = editor("en")
    @Test fun arabic() = editor("ar")

    private fun meta() = Libraries.byKey(game.key)!!.meta

    /** A keeps it, Undo takes it back, Y then A is Tandem's own crop again, and the other screen keeps its own. */
    @Test fun keptAndUndone() {
        start("en")
        adjust(ArtScreen.Top)
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        assertTrue(ArtFraming.open)
        shoulder(KeyEvent.KEYCODE_BUTTON_R1, 700)
        hold(KeyEvent.KEYCODE_DPAD_RIGHT, 500)
        tap(KeyEvent.KEYCODE_BUTTON_A); settle(1500)
        assertFalse(ArtFraming.open)
        val kept = meta().topFrames?.get(wide.path)
        assertNotNull("A keeps the frame", kept)
        assertTrue("closer: $kept", kept!!.zoom > 1.05f)
        assertEquals("made for this picture", wide.length(), kept.bytes)
        assertNull("the bottom screen's is its own", meta().bottomFrames)
        picture("kept-page-en")
        rule.runOnUiThread { Toasts.act() }; settle()
        assertNull("Undo", meta().topFrames)

        Store.update(game.key) { it.copy(topFrames = mapOf(wide.path to kept)) }; settle()
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        val at = ArtFraming.view
        assertEquals("it opens on what shows now", kept.x, at.x, 0.001f); assertEquals(kept.zoom, at.zoom, 0.001f)
        rule.runOnUiThread { Buttons.press(Button.Y) }; settle(1000)
        tap(KeyEvent.KEYCODE_BUTTON_A); settle(1500)
        assertNull("Y, then A: automatic", meta().topFrames)
    }

    /** A finger on the screen itself, on the whole picture, and the stick; the picture never leaves an edge. */
    @Test fun fingersAndStick() {
        start("en")
        adjust(ArtScreen.Top)
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        shoulder(KeyEvent.KEYCODE_BUTTON_R1, 700)
        fun covers() { val a = ArtFraming.ask!!; assertTrue("${ArtFraming.view}", a.place(ArtFraming.view).covers(a.w, a.h)) }
        val from = ArtFraming.view
        rule.onNodeWithTag(FRAMING_LIVE_TAG).performTouchInput { swipe(center, center + Offset(200f, 0f), 300) }; settle(600)
        val pulled = ArtFraming.view
        assertTrue("the picture goes with the finger: $from, $pulled", pulled.x < from.x - 0.01f); covers()
        rule.onNodeWithTag(FRAMING_CANVAS_TAG).performTouchInput { swipe(center, center + Offset(60f, 0f), 300) }; settle(600)
        val framed = ArtFraming.view
        assertTrue("the frame goes with the finger: $pulled, $framed", framed.x > pulled.x + 0.01f); covers()
        rule.onNodeWithTag(FRAMING_LIVE_TAG).performTouchInput { pinch(center - Offset(40f, 0f), center - Offset(120f, 0f), center + Offset(40f, 0f), center + Offset(120f, 0f), 300) }; settle(600)
        assertTrue("a pinch brings it closer", ArtFraming.view.zoom > framed.zoom * 1.2f); covers()
        val y = ArtFraming.view.y
        rule.runOnUiThread { ArtFraming.stick(0f, -1f) }; settle(4000); rule.runOnUiThread { ArtFraming.stick(0f, 0f) }; settle(500)
        assertTrue("the stick moves it up", ArtFraming.view.y < y); covers()
        picture("edge-top-en")
        rule.runOnUiThread { ArtFraming.cancel() }; settle(600)
        assertNull(meta().topFrames)
    }

    /** The same frame on every layout, and each layout with none, for the two to be compared. */
    @Test fun layouts() {
        start("en")
        rule.runOnUiThread { GameEditor.close() }
        val frame = ArtFrame(0.72f, 0.33f, 2.4f)
        for (l in listOf("grid", "stage", "spotlight", "console", "carousel", "orbit", "prism", "list")) for (framed in listOf(false, true)) {
            for (g in Libraries.games) Store.update(g.key) {
                it.copy(hero = wide.path, topArt = wide.path, bottomArt = wide.path, topFrames = if (framed) mapOf(wide.path to frame) else null, bottomFrames = if (framed) mapOf(wide.path to frame) else null)
            }
            Store.updateSettings { it.copy(look = it.look.copy(homeLayout = l)) }
            settle(4000)
            picture("layout-$l-" + if (framed) "framed" else "plain")
        }
    }

    /** A wallpaper on each screen: chosen, adjusted, on the home, and automatic again with Undo. */
    @Test fun wallpaper() {
        start("en")
        rule.runOnUiThread { GameEditor.close() }
        for (slot in listOf(ScreenSlot.Top, ScreenSlot.Bottom)) {
            val n = slot.name.lowercase()
            val choice = "file:" + wide.path
            Store.updateSettings { it.copy(look = if (slot == ScreenSlot.Top) it.look.copy(wallTop = choice) else it.look.copy(wallBottom = choice)) }
            settle(3000)
            picture("wall-$n-plain")
            rule.runOnUiThread { adjustableWall(slot, choice)!!.open() }; settle(2500)
            assertTrue(ArtFraming.open)
            shoulder(KeyEvent.KEYCODE_BUTTON_R1, 1200)
            hold(KeyEvent.KEYCODE_DPAD_RIGHT, 600); settle(1000)
            picture("wall-$n-editor")
            tap(KeyEvent.KEYCODE_BUTTON_A); settle(3000)
            assertNotNull(Store.settings.look.wallFrames[ArtFrames.wallKey(slot, wide.path)])
            Toasts.message = null; settle(800)
            picture("wall-$n-framed")
            rule.runOnUiThread { adjustableWall(slot, choice)!!.open() }; settle(2500)
            rule.runOnUiThread { Buttons.press(Button.Y) }; settle(800)
            tap(KeyEvent.KEYCODE_BUTTON_A); settle(1000)
            assertNull("automatic", Store.settings.look.wallFrames[ArtFrames.wallKey(slot, wide.path)])
            rule.runOnUiThread { Toasts.act() }; settle(1000)
            assertNotNull("Undo brings it back", Store.settings.look.wallFrames[ArtFrames.wallKey(slot, wide.path)])
        }
        val drawn = adjustableWall(ScreenSlot.Top, "hero")
        assertNull("a drawn backdrop has nothing to adjust", drawn)
        assertNull("nor has a video", adjustableWall(ScreenSlot.Top, "file:" + File(dir, "art/clip.mp4").apply { writeText("x") }.path))
    }

    /** Two games that show the very same file share its frame, so automatic is automatic for both, and Undo restores both. */
    @Test fun oneFileTwoGames() {
        start("en")
        val other = Libraries.games.first { it.key != game.key }
        val frame = ArtFrame(0.6f, 0.5f, 1.5f)
        Store.update(other.key) { it.copy(topArt = wide.path, topFrames = mapOf(wide.path to frame)) }
        adjust(ArtScreen.Top)
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        assertEquals("opens on what shows", 1.5f, ArtFraming.view.zoom, 0.001f)
        rule.runOnUiThread { Buttons.press(Button.Y) }; settle(800)
        tap(KeyEvent.KEYCODE_BUTTON_A); settle(1000)
        assertNull(ArtFrames.of(wide, ArtScreen.Top))
        rule.runOnUiThread { Toasts.act() }; settle(800)
        assertEquals(frame, Store.meta[other.key]?.topFrames?.get(wide.path))
        assertNull(meta().topFrames)
    }

    /** From the wallpaper picker in Settings, and from Make it yours, where it is a draft its own Undo takes back. */
    @Test fun pickerAndStudio() {
        start("en")
        rule.runOnUiThread { GameEditor.close() }
        val wall = File(wallpaperDir, "Star Drift.png")
        val key = ArtFrames.wallKey(ScreenSlot.Top, wall.path)
        Store.updateSettings { it.copy(look = it.look.copy(wallTop = "file:" + wall.path)) }
        settle(3000)
        rule.runOnUiThread { Studio.show() }; settle(2000)
        val spot = Studio.spots().map { it.id }.firstOrNull { id ->
            rule.runOnUiThread { Studio.show(spot = id) }; settle(600)
            Studio.rows().any { it.en == "Top screen" && it.adjust != null }
        }
        assertNotNull("a part of Make it yours has the wallpaper", spot)
        val row = Studio.rows().first { it.en == "Top screen" }
        rule.runOnUiThread { Studio.focusKnob(row.en) }; settle(1200)
        rule.runOnUiThread { Studio.tapKnob(row.en) }; settle(1500)
        assertNotNull("offered with the knob held", ArtFraming.offered)
        picture("studio-knob-en")
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        assertTrue(ArtFraming.open)
        shoulder(KeyEvent.KEYCODE_BUTTON_R1, 900)
        picture("studio-editor-en")
        tap(KeyEvent.KEYCODE_BUTTON_A); settle(2000)
        assertTrue("back in Make it yours", Studio.open)
        assertNotNull(Store.settings.look.wallFrames[key])
        picture("studio-kept-en")
        rule.runOnUiThread { Studio.onButton(Button.Y) }; settle(1500)
        assertNull("its Undo", Store.settings.look.wallFrames[key])
        rule.runOnUiThread { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; settle(2000)
        assertNull("nothing was saved", Store.settings.look.wallFrames[key])

        rule.runOnUiThread { ChoicePicker.open(row) }; settle(2500)
        assertNotNull("the picker offers it", ArtFraming.offered)
        picture("picker-en")
        rule.runOnUiThread { Buttons.press(Button.R2) }; settle(2500)
        shoulder(KeyEvent.KEYCODE_BUTTON_R1, 900)
        tap(KeyEvent.KEYCODE_BUTTON_A); settle(1500)
        assertNotNull(Store.settings.look.wallFrames[key])
        assertNull("the picker is done", ChoicePicker.row)
        assertNull("and offers nothing", ArtFraming.offered)
    }

    /** Where "R2 Adjust" is said: on the picture with [one] screen, with two in the lower one's row and nowhere else. */
    private fun offers(one: Boolean): List<Int> {
        if (one) return rule.onAllNodesWithTag("adjust-chip", useUnmergedTree = true).fetchSemanticsNodes().indices.toList()
        assertEquals("no chip on the picture too", 0, rule.onAllNodesWithTag("adjust-chip", useUnmergedTree = true).fetchSemanticsNodes().size)
        val said = rule.onAllNodes(adjusts, useUnmergedTree = true).fetchSemanticsNodes()
        return said.indices.filter { said[it].layoutInfo.isPlaced }.onEach { assertTrue("said on the lower screen", said[it].boundsInRoot.left >= 960f) }
    }
    private val adjusts get() = hasText(Tx.s(R.string.frame_adjust)) and hasAnyAncestor(hasTestTag("button-hint"))
    private fun tapOffer(one: Boolean) {
        (if (one) rule.onNodeWithTag("adjust-chip", useUnmergedTree = true) else rule.onAllNodes(adjusts, useUnmergedTree = true)[offers(false).single()]).performTouchInput { click() }; settle(2500)
    }

    /** "R2 Adjust" for the big preview and for the highlighted wallpaper: a finger opens it, and it is there only when R2 does something. */
    private fun plain(lang: String, one: Boolean) {
        ScreenRoles.hasBottom = !one
        try {
            val n = (if (one) "one-" else "") + lang
            start(lang, one = one)
            for (s in if (one) listOf(ArtScreen.Top) else ArtScreen.entries) {
                rule.runOnUiThread { GameEditor.edit(game); GameEditor.section = GameEditSection.Art; ScreenArtUi.openScreen(game, s) }; settle(3000)
                picture("chip-${s.name.lowercase()}-$n")
                assertEquals("on the preview", 1, offers(one).size)
                oneB("${s.name}, one: $one")
                tapOffer(one)
                assertTrue("a finger opens it", ArtFraming.open)
                rule.runOnUiThread { ArtFraming.cancel() }; settle(800)
                rule.runOnUiThread { GameEditor.close() }; settle(800)
            }
            // The wallpapers: on a picture, and none on a drawn one.
            val wall = "file:" + File(wallpaperDir, "Star Drift.png").path
            Store.updateSettings { it.copy(look = it.look.copy(wallTop = wall)) }; settle(1500)
            rule.runOnUiThread { Studio.show() }; settle(1500)
            var row: SettingRow? = null
            for (id in Studio.spots().map { it.id }) {
                rule.runOnUiThread { Studio.show(spot = id) }; settle(400)
                row = Studio.rows().firstOrNull { it.adjust != null && it.selected == wall }; if (row != null) break
            }
            assertNotNull("a wallpaper row", row)
            rule.runOnUiThread { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; settle(1500)
            rule.runOnUiThread { ChoicePicker.open(row!!) }; settle(2500)
            picture("chip-walls-$n")
            assertEquals("on the highlighted wallpaper alone", 1, offers(one).size)
            tapOffer(one)
            assertTrue("a finger opens it, and doesn't choose the card", ArtFraming.open && ChoicePicker.row != null)
            rule.runOnUiThread { ArtFraming.cancel(); ChoicePicker.close() }; settle(1000)
            Store.updateSettings { it.copy(look = it.look.copy(wallTop = "hero")) }; settle(1000)
            rule.runOnUiThread { Studio.show() }; settle(1000)
            rule.runOnUiThread { Studio.show(spot = Studio.spots().map { it.id }.first { id -> Studio.show(spot = id); Studio.rows().any { it.en == row!!.en && it.adjust != null } }) }; settle(600)
            val drawn = Studio.rows().first { it.en == row!!.en && it.adjust != null }
            rule.runOnUiThread { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; settle(1500)
            rule.runOnUiThread { ChoicePicker.open(drawn) }; settle(2000)
            picture("chip-drawn-$n")
            assertEquals("nothing to adjust, nothing said", 0, offers(one).size); assertNull(ArtFraming.offered)
            rule.runOnUiThread { ChoicePicker.close() }; settle(500)
        } finally {
            ScreenRoles.hasBottom = true
            Store.updateSettings { it.copy(look = it.look.copy(wallTop = "theme")) }
            Lang.choose("en")
        }
    }

    @Test fun plainEnglish() = plain("en", one = false)
    @Test fun plainArabic() = plain("ar", one = false)
    @Test fun plainOneScreen() = plain("en", one = true)
    @Test fun plainOneScreenArabic() = plain("ar", one = true)

    /** B is one button: it does one thing, and is said once. */
    private fun oneB(what: String) {
        val b = rule.onAllNodes(hasText("B") and hasAnyAncestor(hasTestTag("button-hint")), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.distinct()
        assertEquals("$what: B at $b", 1, b.size)
    }

    /** The words cut from [left] on. */
    private fun cut(left: Float): List<String> =
        rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.left >= left && it.boundsInRoot.width > 0f }.mapNotNull { n ->
            val r = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
            r.firstOrNull()?.takeIf { t -> (0 until t.lineCount).any(t::isLineEllipsized) }?.layoutInput?.text?.text
        }

    /** Screens swapped: said once then too, wherever it stands. */
    @Test fun plainSwapped() {
        ScreenRoles.bottomShowing = true
        try {
            start("en", swapped = true)
            // The home stays under the page: what it cuts of its tiles' names is not the page's.
            val under = cut(960f)
            for (s in ArtScreen.entries) {
                rule.runOnUiThread { GameEditor.edit(game); GameEditor.section = GameEditSection.Art; ScreenArtUi.openScreen(game, s) }; settle(3000)
                picture("chip-swapped-${s.name.lowercase()}")
                assertEquals("${s.name}, swapped", 1, rule.onAllNodes(adjusts, useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced })
                oneB("${s.name}, swapped")
                assertEquals("${s.name}, swapped: a picture's name or size is cut", emptyList<String>(), cut(960f) - under.toSet())
                rule.runOnUiThread { GameEditor.close() }; settle(800)
            }
        } finally {
            ScreenRoles.bottomShowing = false
            Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) }
        }
    }

    /** Screens swapped: each screen's frame stays with the screen, whichever of the two shows the library. */
    @Test fun swapped() {
        ScreenRoles.bottomShowing = true
        try {
            start("en", swapped = true)
            assertTrue(ScreenRoles.libraryOnBottom)
            val top = ArtFrame(0.2f, 0.4f, 2.4f)
            val bottom = ArtFrame(0.72f, 0.33f, 2.4f)
            for (l in listOf("stage", "carousel")) for (framed in listOf(false, true)) {
                for (g in Libraries.games) Store.update(g.key) {
                    it.copy(hero = wide.path, topArt = wide.path, bottomArt = wide.path, topFrames = if (framed) mapOf(wide.path to top) else null, bottomFrames = if (framed) mapOf(wide.path to bottom) else null)
                }
                Store.updateSettings { it.copy(look = it.look.copy(homeLayout = l)) }
                settle(4000)
                picture("swapped-$l-" + if (framed) "framed" else "plain")
            }
        } finally {
            ScreenRoles.bottomShowing = false
            Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) }
        }
    }
}
