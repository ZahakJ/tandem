package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.RenderNode
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

/** Tandem may read the games. */
@Implements(android.os.Environment::class)
class FilesAllowed : ShadowEnvironment() {
    companion object { @JvmStatic @Implementation fun isExternalStorageManager(): Boolean = true }
}

/** Tandem's windows while nobody sees them (a game in front, the handheld asleep): no frames, and nothing moves. */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w3200dp-h1080dp-land-mdpi")
class StillBehindTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** The display's frames, counted for each one a window asks for; one that never has enough waits for [fresh]. */
    private class Counted : MonotonicFrameClock {
        var asked = 0
            private set
        private val full = MutableStateFlow(false)
        private val real = AndroidUiDispatcher.CurrentThread[MonotonicFrameClock]!!
        fun fresh() { asked = 0; full.value = false }
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            if (++asked > 400) { full.value = true; full.first { !it } }
            return real.withFrameNanos(onFrame)
        }
    }

    /** A window of Tandem's as Android has them, with a life of its own. */
    private class Win(a: ComponentActivity, x: Int, w: Int, clock: MonotonicFrameClock, content: @Composable () -> Unit) : LifecycleOwner {
        private val life = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = life
        private val view = ComposeView(a)

        init {
            view.setViewTreeLifecycleOwner(this)
            view.compositionContext = view.createLifecycleAwareWindowRecomposer(AndroidUiDispatcher.CurrentThread + clock, life)
            view.setContent { CompositionLocalProvider(LocalDensity provides Density(2f, 1f), LocalLibraryGuest provides true) { content() } }
            a.addContentView(view, FrameLayout.LayoutParams(w, 1080).apply { leftMargin = x })
        }

        /** Its content let go, or its library still counts in the next test. */
        fun close() = view.disposeComposition()
        fun hide() { life.currentState = Lifecycle.State.CREATED; view.visibility = View.GONE }
        fun show() { life.currentState = Lifecycle.State.RESUMED; view.visibility = View.VISIBLE }
    }

    private val open = ArrayList<Win>()
    @After fun closed() { open.forEach { it.close() } }

    /** A test that ended while Compose waited for a frame leaves its dispatcher waiting for good: nothing after it is composed. */
    @Before fun freshFrames() {
        val d = AndroidUiDispatcher.CurrentThread[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ReflectionHelpers.setField(d, f, false)
        forgetScan()
    }

    private val paper = RenderNode("paper").apply { setPosition(0, 0, 3200, 1080) }

    /**
     * Draws what changed in every window, as a display does. Here none has a surface, so Android never draws them; and
     * Compose lays out what changed only when its window is drawn: a grid whose games come later had no tiles at all.
     */
    private fun draw() {
        val all = ReflectionHelpers.callStaticMethod<Any>(Class.forName("android.view.WindowManagerGlobal"), "getInstance")
        for (v in ReflectionHelpers.getField<List<View>>(all, "mViews").toList()) if (v.visibility == View.VISIBLE && v.isDirty) {
            v.draw(paper.beginRecording(3200, 1080))
            paper.endRecording()
        }
    }

    private fun frames(n: Int, drawn: Boolean = false) = repeat(n) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        if (drawn) draw()
        if (it % 6 == 0) Thread.sleep(4)
    }

    /** Why the library isn't below: the screens were swapped back, or the lower window counts as gone; and what the app said to it. */
    private fun where(): String = "swapped ${Store.settings.look.swapScreens}, window ${ScreenRoles.bottomShowing}, games ${Libraries.all?.sumOf { it.games.size }}, " +
        "scanning ${LibraryScan.scanning}, tiles ${IconGrid.menuData?.second?.size}, libraries ${IconGrid.composed}, at ${Nav.route.key}, clock ${android.os.SystemClock.uptimeMillis()}, said " +
        org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").orEmpty().map { it.msg }.filter { "ottom screen" in it }

    private fun home(layout: String, rows: Int = 2, swap: Boolean = true) {
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings {
            it.copy(
                welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true,
                look = it.look.copy(homeLayout = layout, gridRows = rows, gridRowsBelow = 3, swapScreens = swap),
            )
        }
        Toasts.message = null
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
    }

    /** The library read again: the same games and tiles, all of them new objects. */
    private fun again() {
        Libraries.all = Libraries.all.orEmpty().map { l -> PlatformLibrary(l.platform, l.games.map { it.copy() }, l.art, l.folders) }
        IconGrid.spot?.key?.let { k -> GridCatalog(ctx, Libraries.all.orEmpty()).item(k)?.let { IconGrid.spot = it; Selection.current = it.selected } }
    }

    /** Whatever changes behind the scenes, a hidden window is done with it at once, on every home and either screen. */
    @Test fun settles() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val top = Counted(); val low = Counted()
        val wins = listOf(
            Win(a, 0, 1920, top) { Themes.Driver(); SwapStage(ScreenSlot.Top) { TandemTheme { if (Store.settings.look.swapScreens) BottomContent() else Main(1) } } },
            Win(a, 1920, 1280, low) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (Store.settings.look.swapScreens) Main(1) else BottomContent() } } },
        )
        open += wins
        val wrong = ArrayList<String>()
        for ((layout, rows) in listOf("grid" to 2, "grid" to 1, "console" to 2, "carousel" to 2, "stage" to 2, "library" to 2, "spotlight" to 2, "prism" to 2)) for (swap in listOf(true, false)) {
            home(layout, rows, swap)
            top.fresh(); low.fresh()
            wins.forEach { it.show() }
            frames(200)
            assertTrue("$layout is drawn", top.asked > 0 && low.asked > 0)
            wins.forEach { it.hide() }
            frames(20)
            again()
            frames(30)
            top.fresh(); low.fresh()
            frames(60)
            if (top.asked > 3 || low.asked > 3) wrong += "$layout $rows swap=$swap: ${top.asked} and ${low.asked} frames of 60"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Even something that never stops changing costs no frame behind a [FrameGate], and shows its newest when back. */
    @Test fun closedAsksNothing() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val clock = Counted(); val gate = FrameGate(clock)
        var n by mutableIntStateOf(0)
        var read = 0
        val w = Win(a, 0, 400, gate) { read = n; androidx.compose.runtime.SideEffect { n++ } }
        open += w
        frames(20)
        assertTrue("it runs on: $read", read > 5)
        w.hide(); gate.isOpen = false
        clock.fresh()
        frames(3)
        clock.fresh()
        val was = read
        frames(60)
        assertEquals(0, clock.asked); assertEquals(was, read)
        n = 1000
        w.show(); gate.isOpen = true
        frames(3)
        assertTrue("$read", read >= 1000)
    }

    /** With the library on the bottom screen, taking that screen down out of sight moves nothing and makes no other library. */
    @Config(shadows = [FilesAllowed::class])
    @Test fun takenDownInPeace() = away(5 * 60 + 20)

    /** Ten seconds away, as behind Android's settings: hidden and shown again, with a controller, the highlight is where it was. */
    @Config(shadows = [FilesAllowed::class])
    @Test fun aShortAbsence() {
        // By touch Android gives nothing the focus by itself.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        away(10)
    }

    /** The highlighted tile taken away meanwhile, by touch (Android gives nothing the focus then): its neighbour has the highlight before anything counts it as missing. */
    @Config(shadows = [FilesAllowed::class])
    @Test fun goneMeanwhile() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        away(10, gone = Gone.Away)
    }

    /** The same, gone only once Tandem is back (the games are read again then). */
    @Config(shadows = [FilesAllowed::class])
    @Test fun goneOnReturn() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        away(10, gone = Gone.Back)
    }

    private enum class Gone { Away, Back }

    private fun away(seconds: Int, gone: Gone? = null) {
        val short = seconds < 60
        val roms = File(android.os.Environment.getExternalStorageDirectory(), "ROMs")
        for ((sys, ext) in listOf("gba" to "gba", "snes" to "sfc", "nds" to "nds", "gb" to "gb")) for (i in 1..3) File(roms, "$sys/Game $i.$ext").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }
        home("grid")
        Libraries.all = null
        IconGrid.home = null; IconGrid.menuData = null
        // Another test may have left Tandem on one screen.
        SystemPrefs.update { it.copy(singleScreen = false, roots = listOf(File(roms.parentFile, "Games").path)) }
        val id = ShadowDisplayManager.addDisplay("w1280dp-h1080dp-land-mdpi", 2)
        val c = Robolectric.buildActivity(MainActivity::class.java)
        var base: Context = c.get()
        while (base is android.content.ContextWrapper) base = base.baseContext
        ReflectionHelpers.setField(base, "mContextType", 2)
        ReflectionHelpers.setField(base, "mDisplay", ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0))
        for (at in listOf(ctx, c.get())) Shadows.shadowOf(at.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(id)).setFlags(android.view.Display.FLAG_PRESENTATION)
        assertNotNull(io.github.zahakj.tandem.LaunchDisplay.presentation(c.get()))
        // The clock here starts at nothing, which is just after everything.
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
        c.create().start().resume().visible()
        // The games are read on threads of their own, in real time.
        val end = System.nanoTime() + 20_000_000_000
        var below = false
        fun step(at: String) { frames(6, drawn = true); if (ScreenRoles.libraryOnBottom) below = true else if (below) org.junit.Assert.fail("above $at: ${where()}") }
        while (IconGrid.menuData == null && System.nanoTime() < end) step("before the tiles")
        assertNotNull("the tiles are there", IconGrid.menuData)
        repeat(84) { step("in frame ${it * 6} of the start") }
        assertTrue("the library is below: ${where()}", ScreenRoles.libraryOnBottom)
        assertEquals("one library: ${where()}", 1, IconGrid.composed)
        val key = IconGrid.home!!.slots.last { IconGrid.menuData!!.first.item(it) != null }
        FocusMemory.remember(Route.Home.key, key); Nav.focusTick++
        frames(120, drawn = true)
        assertEquals(key, FocusMemory.get(Route.Home.key))
        val said = Selection.current
        assertNotNull(said)
        c.pause().stop()
        fun takeAway() = io.github.zahakj.tandem.data.IconGridStore.remove(key, default = true)
        if (gone == Gone.Away) takeAway()
        repeat(seconds) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
        frames(60, drawn = true)
        if (!short) assertEquals("no library where nobody sees it", 0, IconGrid.composed)
        assertTrue("it still belongs below", ScreenRoles.libraryOnBottom)
        if (gone != null) {
            c.start().resume()
            if (gone == Gone.Back) takeAway()
            // ControlsGuard looks after 0.7 s and may give the screens back for good.
            val by = (ControlsGuard.GRACE_MS / 16).toInt()
            var at = -1
            repeat(300) {
                frames(1, drawn = true)
                assertTrue("the screens stay swapped in frame $it: ${where()}", Store.settings.look.swapScreens && ScreenRoles.libraryOnBottom)
                if (at < 0 && FocusMemory.holder(Route.Home.key).let { h -> h != null && h != key }) at = it
            }
            assertTrue("the tile is gone", !PageFocus.has(Route.Home.key, key))
            assertTrue("a highlight in frame $at", at in 0 until by)
            assertTrue("it stays: ${FocusMemory.holder(Route.Home.key)}", FocusMemory.holder(Route.Home.key).let { h -> h != null && h != key })
            println("$gone: a highlight in frame $at")
            c.pause().stop().destroy()
            return
        }
        assertEquals(key, FocusMemory.get(Route.Home.key)); assertEquals(said, Selection.current)
        c.start().resume()
        // Told otherwise, the top screen made a library of its own for the first frames back, and that moved the highlight.
        repeat(300) {
            frames(1, drawn = true)
            assertTrue("above in frame $it", ScreenRoles.libraryOnBottom)
            assertTrue("two libraries in frame $it", IconGrid.composed <= 1)
            assertEquals("the place in frame $it", key, FocusMemory.get(Route.Home.key))
        }
        assertTrue("back below", ScreenRoles.libraryOnBottom)
        assertEquals("one library: ${where()}", 1, IconGrid.composed)
        assertEquals(key, FocusMemory.get(Route.Home.key)); assertEquals(said, Selection.current)
        c.pause().stop().destroy()
    }
}
