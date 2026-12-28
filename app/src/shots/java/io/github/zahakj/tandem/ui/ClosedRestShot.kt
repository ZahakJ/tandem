package io.github.zahakj.tandem.ui

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Bindings
import io.github.zahakj.tandem.Chords
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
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

/**
 * Settings and the Start panel are composed while they are closed. A place opening or closing must compose nothing of them,
 * and opened they show what is true then, on the right row. Pictures in `closedrest/`. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class ClosedRestShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "closedrest").apply { mkdirs() } }
    private val main = StartMenu.ROUTE + ":main"

    /** Both clocks go on: Compose's, and the device's, by which a double press is told and a rest measured. */
    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) {
            rule.mainClock.advanceTimeBy(100)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            rule.waitForIdle(); io.github.zahakj.tandem.rest(8)
        }
    }
    private fun ui(run: () -> Unit) { rule.runOnUiThread(run); Snapshot.sendApplyNotifications() }
    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }
    private fun press(code: Int) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (what in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                rule.activity.dispatchKeyEvent(KeyEvent(now, now, what, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(500)
    }

    private fun calm() {
        Places.closeAll(); StartMenu.close(); Nav.closeOverlays(); SettingsSearch.close(); FolderPopup.close()
        IconGrid.openFolder = null; IconGrid.menu = null; TopBarFocus.returnTo = null; Toasts.message = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Selection.current = Selected.Home
        Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, 0L)
    }

    private enum class Screens { Two, Swapped, One }

    private fun open(screens: Screens, tag: String = "en") {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        val swapped = screens == Screens.Swapped
        ScreenRoles.hasBottom = screens != Screens.One
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", swapScreens = swapped)) }
        ControllerStore.setBindings(Bindings.defaults); Chords.reset()
        calm(); FocusMemory.forget(main)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize()) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (swapped) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (screens != Screens.One) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swapped) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
        // Both have been open, and are kept from then on.
        ui { StartMenu.show() }; settle(2500)
        ui { StartMenu.close() }; settle(1500)
        ui { Nav.go(Route.Settings) }; settle(4000)
        assertEquals("Settings opens", Route.Settings, Nav.route)
        ui { Nav.back() }; settle(5000)
        rests()
    }

    /** Nobody presses anything until all that waits for that has been done. */
    private fun rests() = repeat(3) { io.github.zahakj.tandem.rest(600); settle(1600) }

    @After fun away() { ui { calm(); ScreenRoles.hasBottom = true; ScreenRoles.bottomShowing = false; Lang.choose("en") } }

    @OptIn(InternalComposeTracingApi::class)
    private fun composed(what: () -> Unit): Map<String, Int> {
        val n = HashMap<String, Int>()
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { val f = info.substringBefore(" (").substringAfterLast('.'); n[f] = (n[f] ?: 0) + 1 }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = true
        })
        try { what() } finally {
            // None can be taken off again: one that is not tracing is the same.
            Composer.setTracer(object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                override fun traceEventEnd() {}
                override fun isTraceInProgress() = false
            })
        }
        return n
    }

    private val closed = listOf("CatalogSource", "SettingsScreen", "StartPage", "StartRow")

    private fun nothing(name: String, what: () -> Unit) {
        val seen = composed { ui(what); settle(1000) }
        assertTrue("$name: something is composed", seen.isNotEmpty())
        assertEquals("$name: of what is closed", emptyMap<String, Int>(), seen.filterKeys { it in closed })
    }

    private fun turns(screens: Screens) {
        open(screens)
        val ctx = rule.activity
        for (id in listOf("stats", "achievements", "journal", "upnext")) {
            nothing("$screens: $id opens") { openTool(ctx, id) }
            assertTrue("$id is there", Places.open)
            rests()
            assertEquals("$id: at rest its row has come", 1, rows())
            nothing("$screens: $id closes") { Places.closeAll() }
            rests()
            assertEquals("$id: and gone", 0, rows())
        }
    }

    @Test fun placesLeaveTheClosedAlone() = turns(Screens.Two)
    @Test fun placesLeaveTheClosedAloneSwapped() = turns(Screens.Swapped)
    @Test fun placesLeaveTheClosedAloneOnOneScreen() = turns(Screens.One)

    private fun rows(): Int = StartTool.shown.size

    private fun fresh(screens: Screens) {
        open(screens)
        val ctx = rule.activity
        // Start right after the place opened, before anything rested: its row is in the first frame.
        ui { openTool(ctx, "stats") }; settle(400)
        assertEquals("closed, it waits", 0, rows())
        val first = composed { ui { StartMenu.show() }; rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        assertTrue("the row comes with the panel: $first", rows() == 1 && (first["StartRow"] ?: 0) >= 1)
        settle(1500)
        assertEquals("on this place's row, the first", "toollayout", FocusMemory.get(main))
        save("$screens-start-over-stats")
        // Left on the row below, closed and opened again: that row. With swapped screens the row keeps the focus after Start has
        // closed (both screens are one window here), as it always has: where it opens again isn't asked there.
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("moved", StartMenu.STUDIO, FocusMemory.get(main))
        ui { StartMenu.close() }; settle(300)
        assertEquals("it keeps its row while it goes", 1, rows())
        ui { StartMenu.show() }; settle(1500)
        if (screens != Screens.Swapped) assertEquals("opened again", StartMenu.STUDIO, FocusMemory.get(main))
        assertEquals(1, rows())
        // The place is closed under the closed panel: opened at once, the row is gone.
        ui { StartMenu.close() }; settle(600)
        ui { Places.closeAll() }; settle(100)
        ui { StartMenu.show() }
        assertEquals("no place, no row", 0, rows())
        settle(1500)
        if (screens != Screens.Swapped) assertEquals("over the home, the one under Make it yours", "apps", FocusMemory.get(main))
        save("$screens-start-over-home")
        ui { StartMenu.close() }; settle(1500)
        // Settings says what changed while it was closed, and stands where it was.
        ui { Nav.go(Route.Settings) }; settle(2500)
        assertEquals(Route.Settings, Nav.route)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        val at = FocusMemory.get(Route.Settings.key)
        val was = SharedCatalog.latest
        save("$screens-settings")
        ui { Nav.back() }; settle(1500)
        ui { ExtrasStore.update { it.copy(intensity = if (it.intensity == 0) 1 else 0) }; Nav.go(Route.Settings) }; settle(200)
        assertEquals(Route.Settings, Nav.route)
        assertTrue("the list is new", SharedCatalog.latest !== was)
        settle(2000)
        assertEquals("Settings stands where it was", at, FocusMemory.get(Route.Settings.key))
        save("$screens-settings-again")
    }

    /** Stats on the lower screen: its buttons on the upper one stand aside for Start, which has its own, and come back after it. */
    @Test fun startOverStatsHasTheOnlyButtonsSwapped() {
        open(Screens.Swapped)
        ui { ScreenRoles.bottomShowing = true }; settle(500)
        assertTrue(ScreenRoles.libraryOnBottom)
        ui { openTool(rule.activity, "stats") }; settle(2500); save("Swapped-buttons-before")
        fun buttons() = rule.onAllNodes(hasText(rule.activity.getString(io.github.zahakj.tandem.R.string.common_back)) and hasAnyAncestor(hasTestTag("stats-deck")), useUnmergedTree = true)
            .fetchSemanticsNodes().count { n -> generateSequence(n.layoutInfo) { it.parentInfo }.all { it.isPlaced } }
        assertEquals("its own to begin with", 1, buttons())
        ui { StartMenu.show() }; settle(1500); save("Swapped-buttons-start")
        assertEquals("no other row takes its place: it goes for Start", null, KeyHints.row)
        assertEquals("under Start", 0, buttons())
        ui { StartMenu.close() }; settle(1500); save("Swapped-buttons-after")
        assertEquals("back again", 1, buttons())
    }

    /** Settings on the lower screen, whose tiles are narrow: no word of a name is broken or cut. */
    private fun names(tag: String) {
        open(Screens.Swapped, tag)
        ui { ScreenRoles.bottomShowing = true }; settle(500)
        ui { Nav.go(Route.Settings) }; settle(3000); save("Swapped-settings-$tag")
        val c = io.github.zahakj.tandem.Tx
        val all = SharedCatalog.latest!!.filter { it.parent == null }.map { it.title } + c.s(io.github.zahakj.tandem.R.string.settings_hint_search)
        val wrong = ArrayList<String>()
        for (name in all) {
            // A Japanese name is put on two lines at a phrase, with a line break of its own.
            val nodes = rule.onAllNodes(SemanticsMatcher(name) { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.replace("\n", "") == name } == true }, useUnmergedTree = true)
                .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
            if (nodes.isEmpty()) wrong += "$name isn't there"
            for (n in nodes) {
                val l = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
                if (l.multiParagraph.didExceedMaxLines || (0 until l.lineCount).any { l.isLineEllipsized(it) }) wrong += "$name is cut"
                // A line that ends inside a run of letters. (Japanese and Chinese may break between any two signs.)
                if (tag != "ja" && tag != "zh-CN") for (i in 0 until l.lineCount - 1) l.getLineEnd(i).let { e -> if (name[e - 1].isLetter() && name[e].isLetter()) wrong += "$name breaks after ${name.take(e)}" }
            }
        }
        assertEquals(tag, emptyList<String>(), wrong)
    }

    @Test fun settingsNamesAreWholeSwappedEnglish() = names("en")
    @Test fun settingsNamesAreWholeSwappedFrench() = names("fr")
    @Test fun settingsNamesAreWholeSwappedSpanish() = names("es")
    @Test fun settingsNamesAreWholeSwappedPortuguese() = names("pt-BR")
    @Test fun settingsNamesAreWholeSwappedArabic() = names("ar")
    @Test fun settingsNamesAreWholeSwappedJapanese() = names("ja")
    @Test fun settingsNamesAreWholeSwappedChinese() = names("zh-CN")

    @Test fun openedTheyAreTrue() = fresh(Screens.Two)
    @Test fun openedTheyAreTrueSwapped() = fresh(Screens.Swapped)
    @Test fun openedTheyAreTrueOnOneScreen() = fresh(Screens.One)
}
