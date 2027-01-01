package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

/**
 * A and B in turn, faster than a page comes and goes, through the whole of the app's own way for a key: each A opens the tile
 * it began on and each B closes it. An A lost on the way made the B after it the home's own, which goes to the first tile.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-land-mdpi", shadows = [FilesAllowed::class])
class FastPressesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val home = Route.Home.key

    @Before fun freshFrames() {
        val d = androidx.compose.ui.platform.AndroidUiDispatcher.CurrentThread[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ReflectionHelpers.setField(d, f, false)
        forgetScan()
    }

    private fun frames(n: Int) = repeat(n) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        if (it % 6 == 0) Thread.sleep(4)
    }

    private val paper = android.graphics.RenderNode("paper").apply { setPosition(0, 0, 1920, 1080) }

    /** Drawn, or a layout just put on is never laid out here (StillBehindTest), and its dock isn't there. */
    private fun drawn(a: MainActivity, n: Int) = repeat(n) {
        frames(1)
        a.window.decorView.draw(paper.beginRecording(1920, 1080)); paper.endRecording()
    }

    private fun open(): MainActivity {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val roms = File(android.os.Environment.getExternalStorageDirectory(), "ROMs")
        for ((sys, ext) in listOf("gba" to "gba", "snes" to "sfc")) for (i in 1..3) File(roms, "$sys/Game $i.$ext").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridRows = 2, swapScreens = false)) }
        SystemPrefs.update { it.copy(singleScreen = true, roots = listOf(File(roms.parentFile, "Games").path)) }
        IconGridStore.update { it.copy(added = (it.added + listOf("allapps", "app:tandem:settings")).distinct()) }
        // Settings on the grid and in the dock too: two tiles by one name.
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(showDock = true, dock = listOf("tandem:settings")) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Libraries.all = null
        val c = Robolectric.buildActivity(MainActivity::class.java)
        var base: Context = c.get()
        while (base is android.content.ContextWrapper) base = base.baseContext
        ReflectionHelpers.setField(base, "mContextType", 2)
        ReflectionHelpers.setField(base, "mDisplay", ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0))
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
        c.create().start().resume().visible(); c.windowFocusChanged(true)
        frames(500)
        return c.get()
    }

    @After fun quickFrames() = ShadowChoreographer.setFrameDelay(Duration.ofMillis(1))

    /** One window for both: a second one in the same process never gets the focus here. */
    @Test fun theHighlightStaysOnTheTile() {
        val a = open()
        val wrong = bursts(a) + goingBack(a)
        assertEquals("", wrong.joinToString("\n"))
    }

    private fun bursts(a: MainActivity): List<String> {
        val main = Handler(Looper.getMainLooper())
        val wrong = ArrayList<String>()
        for ((layout, tile) in listOf("grid" to "allapps", "grid" to "app:tandem:settings", "stage" to "app:*", "stage" to "app:tandem:settings", "carousel" to "app:*", "carousel" to "app:tandem:settings")) for (rolled in listOf(false, true)) for (gap in listOf(4L, 9L, 17L, 30L, 45L, 70L, 120L)) {
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(1))
            while (Nav.back()) Unit
            Panels.close(); frames(40)
            if (Store.settings.look.homeLayout != layout) { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }; drawn(a, 200) }
            PageFocus.request(home, tile); frames(60)
            if (FocusMemory.holder(home) != tile) { wrong += "$layout $tile: the highlight does not stay there, but goes to ${FocusMemory.holder(home)}"; continue }
            // Frames as long as a screen's: here they last a millisecond, and no press is ever early.
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            var opened = 0
            var was = false
            val way = arrayListOf<String?>(tile)
            fun see() {
                val now = Panels.apps || Nav.route != Route.Home
                if (now && !was) opened++
                was = now
                FocusMemory.get(home).let { if (way.last() != it) way += it }
            }
            var at = 0L
            val down = HashMap<Int, Long>()
            repeat(5) {
                val aDown = KeyEvent.KEYCODE_BUTTON_A to KeyEvent.ACTION_DOWN; val aUp = KeyEvent.KEYCODE_BUTTON_A to KeyEvent.ACTION_UP
                val bDown = KeyEvent.KEYCODE_BUTTON_B to KeyEvent.ACTION_DOWN; val bUp = KeyEvent.KEYCODE_BUTTON_B to KeyEvent.ACTION_UP
                // A thumb that rolls is on B before it has left A.
                for ((code, act) in if (rolled) listOf(aDown, bDown, aUp, bUp) else listOf(aDown, aUp, bDown, bUp)) {
                    main.postDelayed({ val t = SystemClock.uptimeMillis(); if (act == KeyEvent.ACTION_DOWN) down[code] = t; a.dispatchKeyEvent(KeyEvent(down[code]!!, t, act, code, 0)); see() }, at)
                    at += gap
                }
            }
            for (t in 0..at + 1500 step 3) main.postDelayed(::see, t)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(at + 1500))
            if (way.size > 1 || was || opened != 5 || FocusMemory.holder(home) != tile)
                wrong += "$layout $tile, $gap ms${if (rolled) " rolled" else ""}: over $way, opened $opened of 5, ${if (was) "still open" else "closed"}, the highlight on ${FocusMemory.holder(home)}"
        }
        return wrong
    }

    /** As the page left lets the highlight go, Android gives a window without one its first tile: that is no move of the player's. */
    private fun goingBack(a: MainActivity): List<String> {
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "grid")) }; drawn(a, 200)
        val tile = "app:tandem:settings"
        PageFocus.request(home, tile); frames(60)
        if (FocusMemory.holder(home) != tile) return listOf("back from Settings: never on its tile")
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        fun press(code: Int) {
            val t = SystemClock.uptimeMillis()
            a.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(4))
            a.dispatchKeyEvent(KeyEvent(t, t + 4, KeyEvent.ACTION_UP, code, 0))
        }
        val main = Handler(Looper.getMainLooper())
        val way = arrayListOf<String?>()
        for (i in 1..3) {
            press(KeyEvent.KEYCODE_BUTTON_A)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(800))
            if (Nav.route != Route.Settings) { way += "A $i opened nothing"; break }
            for (t in 0L..900L step 4) main.postDelayed({
                if (Nav.route == Route.Home && FocusMemory.holder(home) == null) a.window.decorView.run { clearFocus(); requestFocus() }
                FocusMemory.get(home).let { if (way.lastOrNull() != it) way += it }
            }, t)
            press(KeyEvent.KEYCODE_BUTTON_B)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        }
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(1))
        return if (way == listOf<String?>(tile) && FocusMemory.holder(home) == tile) emptyList() else listOf("back from Settings: over $way, the highlight on ${FocusMemory.holder(home)}")
    }
}
