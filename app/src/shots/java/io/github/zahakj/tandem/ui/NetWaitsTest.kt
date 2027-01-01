package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainAwake
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplayManager

/** The net under the library on the bottom screen (ControlsGuard, BottomScreen.watchControls), on a real bottom window whose content the test holds back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-land-mdpi")
class NetWaitsTest {
    /** Or the late tile is composed in the first test alone. */
    @get:Rule val awake = MainAwake()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var screen: BottomScreen
    private val token = Any()

    private val swapped get() = ScreenRoles.libraryOnBottom
    private fun pass(ms: Long) = repeat((ms / 50).toInt()) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) }

    private fun content(v: View): ComposeView? =
        v as? ComposeView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { content(g.getChildAt(it)) } }
    private val page get() = content(screen.window!!.decorView)!!

    /** Something on the page that is said to take the focus; it does only when [content] has it too. */
    private fun tile(r: FocusRequester = FocusRequester()) { PageFocus.add(token, page.rootView, null, Route.Home.key, "first", r) }

    @Before fun start() {
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        SystemPrefs.update { it.copy(singleScreen = false) }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, look = it.look.copy(homeLayout = "grid", swapScreens = true)) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        assertNotNull("the games are loaded", Libraries.all)
        val id = ShadowDisplayManager.addDisplay("w1280dp-h1080dp-land-mdpi", 2)
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        for (at in listOf(ctx, a)) Shadows.shadowOf(at.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(id)).setFlags(android.view.Display.FLAG_PRESENTATION)
        assertNotNull(LaunchDisplay.presentation(a))
        screen = BottomScreen.showOn(a)!!
        // Nothing below yet, as between the games and the first tile.
        page.setContent { }
        // This page stands for the library, which says itself that the highlight may be here (OneHighlight.Rule).
        OneHighlight.set(page, true)
        pass(200)
        assertTrue("the library belongs below", ScreenRoles.libraryOnBottom)
        assertFalse("nothing below holds the focus", page.hasFocus() || page.requestFocus())
    }

    @After fun over() {
        PageFocus.remove(token)
        if (::screen.isInitialized) screen.dismiss()
        ScreenRoles.choose(false)
    }

    private fun lateTile() {
        pass(6_000)
        assertTrue("swapped back while nothing was drawn yet", swapped)
        val r = FocusRequester()
        page.setContent { Box(Modifier.size(80.dp).focusRequester(r).focusable()); LaunchedEffect(Unit) { r.requestFocus() } }
        tile(r)
        pass(3_000)
        assertTrue("the tile has the controls", page.hasFocus())
        assertTrue("swapped back after the tile came", swapped)
    }

    /** The first tile comes long after the games: the screens stay as the player has them, and the tile gets the controls. */
    @Test fun aSlowStartIsWaitedFor() { screen.watchControls(); lateTile() }

    /** The same with a direction pressed before anything is there to move to. */
    @Test fun aPressDuringASlowStartIsNoReason() {
        assertFalse(screen.forwardKey(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
        lateTile()
    }

    /** Tiles there, and the screen never takes the controls: swapped back as soon as ever, so no button stays dead. */
    @Test fun tilesWithoutTheControlsAreRescued() {
        tile()
        screen.watchControls()
        pass(600)
        assertTrue(swapped)
        pass(200)
        assertFalse("still dead", swapped)
    }

    /** Put back for now: what the player chose stays chosen for the next start, and swapping them again works at once. */
    @Test fun theChoiceStays() {
        tile()
        screen.watchControls()
        pass(1_000)
        assertFalse(swapped)
        Store.flush()
        assertTrue("still the player's choice", Store.settings.look.swapScreens)
        ScreenRoles.choose(true)
        assertTrue("swapped again", swapped)
    }

    /** Tiles that come late and take nothing: a moment for them, then the rescue. */
    @Test fun lateTilesWithoutTheControlsAreRescued() {
        screen.watchControls()
        pass(5_000)
        tile()
        pass(600)
        assertTrue(swapped)
        pass(1_000)
        assertFalse("still dead", swapped)
    }

    /** Nothing ever drawn below: not waited for without end. */
    @Test fun nothingBelowIsRescuedInTheEnd() {
        screen.watchControls()
        pass(14_000)
        assertTrue(swapped)
        pass(2_000)
        assertFalse("still dead", swapped)
    }
}
