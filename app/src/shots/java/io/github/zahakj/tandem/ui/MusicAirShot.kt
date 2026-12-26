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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Sound & music's Music picker in Tandem itself, on both screens (the bottom one beside the top one): every
 * soundtrack has its card, its picture and its line, in English and in Arabic, and picking one is kept. Pictures and
 * what each card said in `music/`. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class MusicAirShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "music").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }

    private fun press(code: Int) {
        val on = rule.activity
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            on.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
            on.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(700)
    }

    private var music: SettingRow? = null

    private fun open(tag: String) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true) }
        Places.closeAll(); ChoicePicker.close(); StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close()
        IconGrid.openFolder = null; IconGrid.menu = null; Nav.menuFor = null; Nav.groupMenu = false; Nav.search = false
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Nav.focusTick++
        Selection.current = Selected.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
                // The row as Settings builds it, with its options, pictures and lines.
                val row = soundSettings(0).rows.first { it.en == "Music" }
                SideEffect { music = row }
            }
        }
        settle(6000)
    }

    /** The picker's cards one after another: a picture of each and what it says. */
    private fun cards(tag: String) {
        open(tag)
        val row = assertNotNull(music).let { music!! }
        val ids = row.options.orEmpty().map { it.first }
        val log = StringBuilder("${row.label}: ${row.options.orEmpty().joinToString { it.second }}; now ${row.selected}\n")
        ui { ChoicePicker.open(row) }
        settle(2500)
        save("picker-$tag")
        val seen = LinkedHashSet<String>()
        fun at() = (Selection.current as? Selected.Setting)?.value.orEmpty()
        fun note() {
            val label = at()
            val id = row.options.orEmpty().firstOrNull { it.second == label }?.first ?: return
            if (!seen.add(id)) return
            log.append("$id: $label; ${row.optionDetails?.get(id).orEmpty()}\n")
            if (id != "off" && id != "folder") save("card-$id-$tag")
        }
        /** Presses [code] for as long as it moves the highlight. */
        fun along(code: Int): Boolean {
            var moved = false
            repeat(ids.size) { val before = at(); press(code); if (at() == before) return moved; moved = true; note() }
            return moved
        }
        // To a corner, then row by row, there and back, whichever way the cards are laid out.
        along(KeyEvent.KEYCODE_DPAD_UP); along(KeyEvent.KEYCODE_DPAD_LEFT)
        note()
        var rows = 0
        while (rows++ < ids.size) {
            along(KeyEvent.KEYCODE_DPAD_RIGHT); along(KeyEvent.KEYCODE_DPAD_LEFT)
            val before = at(); press(KeyEvent.KEYCODE_DPAD_DOWN); if (at() == before) break
            note()
        }
        File(dir, "cards-$tag.txt").writeText(log.toString())
        assertEquals("every card was reached: $log", ids.toSet(), seen)
        // Every soundtrack says what it is like, each differently.
        val tracks = ids - "off" - "folder"
        val lines = tracks.map { row.optionDetails?.get(it).orEmpty() }
        assertTrue("a card has no line: $log", lines.none { it.isBlank() })
        assertEquals("two cards say the same: $log", lines.size, lines.toSet().size)
        // Picking the last one is kept, and the picker closes on it.
        ui { row.pick!!(tracks.last()); ChoicePicker.close() }
        settle(1500)
        assertEquals(tracks.last(), Store.settings.look.soundtrack)
        assertTrue(Store.settings.look.soundtrackPicked)
        ui { ChoicePicker.close() }
    }

    @Test fun english() = cards("en")
    @Test fun arabic() = cards("ar")
}
