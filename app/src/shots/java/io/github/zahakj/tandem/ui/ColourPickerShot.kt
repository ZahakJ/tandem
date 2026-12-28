package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.GridTree
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OwnStatus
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
import kotlin.math.hypot

/**
 * The colour picker (ColourPicker.kt) in Tandem itself, from the places that open it, and the GIF icons option:
 * the D-pad, the stick, L1 / R1, A, B and a finger on the wheel; a typed code; nothing kept in Make it yours until
 * it is saved; a status's own colour, readable however dark; and the option for GIF icons, there only with a tile
 * that wears one. Pictures: <shots>/colour/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class ColourPickerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "colour").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun picture(save: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private var found: List<Hit> = emptyList()

    private fun start(lang: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "grid", accent = null, highlightColor = "item")) }
        IconGridStore.update { it.copy(styles = emptyMap()) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        ColourPicker.cancel()
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); found = rememberSettingsHits() } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun key(code: Int, down: Boolean, repeat: Int = 0) = rule.runOnUiThread { assertTrue("the key is the picker's", ColourPicker.onKey(code, down, repeat)) }
    private fun tap(code: Int) { key(code, true); key(code, false) }

    /** The accent's picker from Make it yours: pad, stick, touch, a code, cancel, keep, and the draft. */
    private fun accent(lang: String) {
        start(lang)
        val before = Store.allSettings.look
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Tune) }
        settle(2500)
        val part = Studio.spots().map { it.id }.plus(null as String?).firstOrNull { p ->
            rule.runOnUiThread { if (p != null) Studio.show(spot = p) else Studio.show(tab = Studio.Tab.Tune) }
            settle(1200)
            Studio.rows().any { it.en == "Accent color" }
        }
        val row = Studio.rows().firstOrNull { it.en == "Accent color" }
        assertNotNull("Accent color is an option of Make it yours (looked on every part, last $part)", row)
        val extra = row!!.pickerExtra
        assertEquals("the swatches come first, Custom colour after them", Tx.s(R.string.look_colour_custom), extra?.first)
        assertTrue(row.options.orEmpty().size >= AccentSwatches.size)
        rule.runOnUiThread { extra!!.second() }
        settle(1500)
        assertTrue(ColourPicker.open)
        val start = ColourPicker.color
        picture("accent-$lang")
        // One press is a fine step; held, the point gathers speed; let go, it stops.
        val x0 = ColourPicker.x
        tap(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(ColourMath.NUDGE, x0 - ColourPicker.x, 0.02f)
        rule.runOnUiThread { ColourPicker.put(Color.White) }
        key(KeyEvent.KEYCODE_DPAD_RIGHT, true)
        settle(300); val first = ColourPicker.x
        settle(300); val second = ColourPicker.x - first
        assertTrue("moves while held ($first)", first > 0.03f)
        assertTrue("faster the longer it is held ($first then $second)", second > first * 1.15f)
        key(KeyEvent.KEYCODE_DPAD_RIGHT, false)
        val rest = ColourPicker.x
        settle(400)
        assertEquals("stops when let go", rest, ColourPicker.x, 0.0001f)
        key(KeyEvent.KEYCODE_DPAD_RIGHT, true); settle(3000); key(KeyEvent.KEYCODE_DPAD_RIGHT, false)
        assertEquals("and never leaves the wheel", 1f, hypot(ColourPicker.x, ColourPicker.y), 0.001f)
        // The stick moves it by how far it is pushed.
        rule.runOnUiThread { ColourPicker.put(Color.White); ColourPicker.stick(0f, -1f) }
        settle(400)
        assertTrue("the stick moves the point up", ColourPicker.y < -0.2f && kotlin.math.abs(ColourPicker.x) < 0.01f)
        rule.runOnUiThread { ColourPicker.stick(0.05f, 0.05f) }
        val still = ColourPicker.y
        settle(300)
        assertEquals("a stick at rest moves nothing", still, ColourPicker.y, 0.0001f)
        // L1 darkens, R1 brightens.
        rule.runOnUiThread { Buttons.press(Button.L1); Buttons.press(Button.L1) }
        settle(300)
        assertEquals(1f - 2 * ColourMath.SHADE, ColourPicker.value, 0.001f)
        rule.runOnUiThread { Buttons.press(Button.R1) }
        settle(300)
        assertEquals(1f - ColourMath.SHADE, ColourPicker.value, 0.001f)
        // A finger on the wheel puts the point under it, and drags it.
        rule.onNodeWithTag(COLOUR_WHEEL_TAG).performTouchInput { down(Offset(width * 0.25f, height * 0.5f)); moveTo(Offset(width * 0.5f, height * 0.25f)); up() }
        settle(300)
        assertEquals(0f, ColourPicker.x, 0.03f); assertEquals(-0.5f, ColourPicker.y, 0.03f)
        rule.onNodeWithTag(COLOUR_SHADE_TAG).performTouchInput { down(Offset(width * 0.5f, height * 0.5f)); up() }
        settle(300)
        assertEquals(0.5f, ColourPicker.value, 0.03f)
        picture("accent-$lang-moved")
        // X types a code instead; one that is none changes nothing.
        rule.runOnUiThread { Buttons.press(Button.X) }
        settle(800)
        val ask = TextEntry.request
        assertNotNull("X asks for a code", ask)
        assertEquals(Tx.s(R.string.look_colour_code_title), ask!!.title())
        val was = ColourPicker.color
        rule.runOnUiThread { TextEntry.request = null; ask.onDone("purple") }
        settle(500)
        assertEquals(was.toArgb(), ColourPicker.color.toArgb())
        rule.runOnUiThread { ask.onDone("f80") }
        settle(500)
        assertEquals(0xFFFF8800.toInt(), ColourPicker.color.toArgb())
        // Nothing has changed yet, and B leaves it so.
        assertEquals("nothing is changed while picking", before.accent, Store.settings.look.accent)
        tap(KeyEvent.KEYCODE_BUTTON_B)
        settle(800)
        assertFalse(ColourPicker.open)
        assertEquals("B changes nothing", before.accent, Store.settings.look.accent)
        assertTrue("and Make it yours is still open under it", Studio.open)
        // Again, and A keeps: the look wears it, as a draft. Left without saving, nothing sticks.
        rule.runOnUiThread { extra!!.second() }
        settle(1000)
        assertEquals("it opens on the colour in use", start.toArgb(), ColourPicker.color.toArgb())
        rule.runOnUiThread { ColourPicker.put(Color(0xFF3366CC)) }
        tap(KeyEvent.KEYCODE_BUTTON_A)
        settle(1500)
        assertFalse(ColourPicker.open)
        assertEquals("#3366CC", Store.settings.look.accent)
        assertEquals("the saved look is as it was: a draft", before.accent, Studio.savedLook?.accent)
        picture("accent-$lang-kept")
        rule.runOnUiThread { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        settle(2500)
        assertEquals("left without saving, the accent is the old one", before.accent, Store.settings.look.accent)
    }

    @Test fun accentColour() = accent("en")
    @Test fun accentColourArabic() = accent("ar")

    /** A status of your own in a very dark colour of your own: kept as a code, and still read on the theme. */
    private fun status(lang: String) {
        start(lang)
        rule.runOnUiThread { StatusEditor.create(null); TextEntry.request = null; StatusEditor.change { it.copy(name = if (lang == "ar") "ألعاب الليل" else "Night games", icon = "moon") } }
        settle(1500)
        picture("status-$lang-editor")
        rule.runOnUiThread { StatusEditor.askColour() }
        settle(1200)
        assertTrue(ColourPicker.open)
        assertEquals(Tx.s(R.string.screens_status_own_color), ColourPicker.ask!!.title)
        rule.runOnUiThread { ColourPicker.put(Color(0xFF10131C)) }
        settle(600)
        picture("status-$lang-dark")
        rule.runOnUiThread { ColourPicker.put(Color(0xFFE8457A)) }
        settle(600)
        picture("status-$lang")
        rule.runOnUiThread { ColourPicker.put(Color(0xFF10131C)) }
        tap(KeyEvent.KEYCODE_BUTTON_A)
        settle(1200)
        val d = StatusEditor.draft!!
        assertEquals("kept as a code", "#10131C", d.tint)
        // Nearly black on a dark theme: its words are moved toward the theme's text until they can be read.
        assertTrue("its colour reads on a card (${Contrast.ratio(d.color, Themes.live.card)})", Contrast.ratio(d.color, Themes.live.card) >= 3f)
        assertEquals("an unknown colour is the first, as before", Palette.Peach, ownColor("teal"))
        assertEquals("a named colour is the theme's shade of it", Palette.Mint, ownColor("mint"))
        picture("status-$lang-editor-own")
        rule.runOnUiThread { StatusEditor.back(); StatusEditor.back() }
        settle()
    }

    @Test fun statusColour() = status("en")
    @Test fun statusColourArabic() = status("ar")

    /** A tile's colour (a folder here): Custom colour… on its Colour page opens the picker on the tile itself; A keeps it. */
    private fun tile(lang: String) {
        start(lang)
        val games = Libraries.all.orEmpty().flatMap { it.games }.take(4)
        IconGridStore.update { c -> c.copy(folders = c.folders + HomeFolder("mine", if (lang == "ar") "ألعابي" else "Mine", games.map { "game:${it.key}" })) }
        val k = GridTree.folderKey("mine")
        rule.runOnUiThread {
            FolderDesign.open(k, FolderDesign.Page.Colour)
            FocusMemory.remember(FolderDesign.pageRoute(k, FolderDesign.Page.Colour), "custom")
        }
        settle(2500)
        picture("tile-$lang-page")
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (act in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.dispatchKeyEvent(KeyEvent(now, now, act, KeyEvent.KEYCODE_DPAD_CENTER, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(1500)
        assertTrue("Custom colour… opens the picker", ColourPicker.open)
        rule.runOnUiThread { ColourPicker.put(Color(0xFF7A3FD0)) }
        settle(800)
        picture("tile-$lang")
        assertNull("nothing is kept while it is open", IconGridStore.config.styles[k]?.color)
        tap(KeyEvent.KEYCODE_BUTTON_A)
        settle(1500)
        assertEquals("A keeps the colour for the tile", Color(0xFF7A3FD0).toArgb(), IconGridStore.config.styles[k]?.color)
        picture("tile-$lang-kept")
        rule.runOnUiThread { FolderDesign.close() }
        settle()
    }

    @Test fun tileColour() = tile("en")
    @Test fun tileColourArabic() = tile("ar")

    /** B on Design, Color: until it is gone its title and its lit tab are Color's (frame by frame: colour/closing-<lang>-<n>.png). */
    private fun closing(lang: String) {
        start(lang)
        val games = Libraries.all.orEmpty().flatMap { it.games }.take(4)
        IconGridStore.update { c -> c.copy(folders = c.folders + HomeFolder("mine", if (lang == "ar") "ألعابي" else "Mine", games.map { "game:${it.key}" })) }
        rule.runOnUiThread { FolderDesign.open(GridTree.folderKey("mine"), FolderDesign.Page.Colour) }
        settle(2500)
        fun said(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t), useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced }
        val title = Tx.s(R.string.grid_design_page, FolderDesign.Page.Colour.label)
        val rows = Tx.s(R.string.grid_design_title_main)
        assertEquals("open on Color", 1 to 0, said(title) to said(rows))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        assertNull("B closes it", FolderDesign.key)
        Snapshot.sendApplyNotifications()
        val seen = ArrayList<Pair<Int, Int>>()
        for (i in 0 until 24) {
            rule.mainClock.advanceTimeByFrame()
            seen += said(title) to said(rows)
            if (i < 12) picture("closing-$lang-${"%02d".format(i)}")
        }
        assertTrue("it fades out over several frames: $seen", seen.count { it.first == 1 } >= 3)
        assertTrue("never the rows' title: $seen", seen.all { it.second == 0 })
        settle()
        assertEquals("gone", 0, said(title))
    }

    @Test fun closingKeepsItsTitle() = closing("en")
    @Test fun closingKeepsItsTitleArabic() = closing("ar")

    /** GIF icons: on no page and no part without a tile that wears a GIF, found by search with how to get one; there with one. */
    @Test fun gifIconsOnlyWithAGifTile() {
        start("en")
        fun offered(): Boolean {
            rule.runOnUiThread { Studio.show(spot = "games") }
            settle(1500)
            val all = Studio.spots().map { it.id }.any { p ->
                rule.runOnUiThread { Studio.show(spot = p) }
                settle(900)
                Studio.rows().any { it.en == "Animated icons" }
            }
            rule.runOnUiThread { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
            settle(1500)
            return all
        }
        assertFalse(AnimatedArt.anyTile())
        assertFalse("no tile wears a GIF: the option is not shown", offered())
        val hit = matchHits(found, normalize("gif icons"), 40).firstOrNull { it.title == Tx.s(R.string.look_grid_animated) }
        assertNotNull("search still finds it", hit)
        assertEquals("with how to get one", Tx.s(R.string.look_grid_animated_none), hit!!.help)
        // A tile gets a GIF as its icon.
        val gif = File(AnimatedArt.dir.apply { mkdirs() }, "spin.gif")
        fun u(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        var bytes = "GIF89a".toByteArray() + u(2, 0, 2, 0, 0x80, 0, 0) + u(0xFF, 0, 0, 0, 0, 0xFF) + u(0x21, 0xFF, 0x0B) + "NETSCAPE2.0".toByteArray() + u(3, 1, 0, 0, 0)
        for (d in listOf(u(3, 0x04, 0x08, 0x14, 0), u(3, 0x4C, 0x98, 0x14, 0))) bytes += u(0x21, 0xF9, 4, 0, 10, 0, 0, 0) + u(0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0) + u(2) + d
        gif.writeBytes(bytes + u(0x3B))
        val tile = "s:" + io.github.zahakj.tandem.Libraries.all.orEmpty().first().platform.id
        rule.runOnUiThread { IconGridStore.setStyle(tile, FolderStyle(icon = FolderStyle.ICON_FILE, iconFile = gif.path)) }
        settle(2500)
        assertTrue("the file is read as one that moves", AnimatedArt.anyTile())
        assertTrue("a tile wears a GIF: the option is shown", offered())
        val row = matchHits(found, normalize("gif icons"), 40).firstOrNull { it.title == Tx.s(R.string.look_grid_animated) }
        assertEquals("and search finds the option itself", Tx.s(R.string.look_grid_animated_help), row?.help)
        rule.runOnUiThread { IconGridStore.update { it.copy(styles = emptyMap()) } }
        settle()
    }
}

/** The three choices of GIF icons side by side, as their cards draw them. Pictures: <shots>/colour/gif-icons-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w720dp-h220dp-land-mdpi")
class GifIconsSceneShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "colour").apply { mkdirs() } }

    private fun scenes(lang: String, theme: String) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(lang)
        Store.updateSettings { it.copy(look = it.look.copy(theme = theme, accent = null)) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                Themes.Driver()
                val modes = listOf(AnimatedArt.ALWAYS to R.string.look_grid_animated_always, AnimatedArt.FOCUSED to R.string.look_grid_animated_focused, AnimatedArt.OFF to R.string.look_grid_animated_off)
                CompositionLocalProvider(LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxSize().background(Palette.Night).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for ((mode, name) in modes) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.height(140.dp).fillMaxSize().clip(RoundedCornerShape(16.dp))) { AnimatedIconsScene(mode) }
                            Text(Tx.s(name), style = MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1)
                        }
                    }
                }
            }
        }
        repeat(20) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "gif-icons-$lang-$theme.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The three are three pictures: each differs from the others over a fair share of its card.
        val w = b.width / 3
        fun apart(i: Int, j: Int): Double {
            var n = 0; var all = 0
            for (y in 20 until b.height / 2 step 2) for (x in 20 until w - 20 step 2) {
                val p = b.getPixel(i * w + x, y); val q = b.getPixel(j * w + x, y); all++
                if (kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255)) > 48) n++
            }
            return n.toDouble() / all
        }
        for ((i, j) in listOf(0 to 1, 1 to 2, 0 to 2)) assertTrue("choices $i and $j look alike (${apart(i, j)})", apart(i, j) > 0.04)
        b.recycle()
    }

    @Test fun english() = scenes("en", "oled")
    @Test fun arabic() = scenes("ar", "oled")
    @Test fun onALightTheme() = scenes("en", "paper")
}
