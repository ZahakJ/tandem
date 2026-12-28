package io.github.zahakj.tandem.monitor

import android.view.Display
import android.view.WindowInsets.Type
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android's bars while the Monitor is open: over the game as the game has them, on the lower screen none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PanelBarsTest {
    private val status = Type.statusBars()
    private val nav = Type.navigationBars()
    private val lower = 4

    @Test fun overTheGameTheyStayAsTheGameHasThem() {
        val top = Display.DEFAULT_DISPLAY
        assertEquals(status, PanelBars.hide(top, nav)); assertEquals(nav, PanelBars.show(top, nav))
        assertEquals(status or nav, PanelBars.hide(top, 0)); assertEquals(0, PanelBars.show(top, 0))
        assertEquals(0, PanelBars.hide(top, status or nav)); assertEquals(status or nav, PanelBars.show(top, status or nav))
    }

    @Test fun onTheLowerScreenNoneEverShows() {
        for (showed in listOf(null, 0, nav, status, status or nav)) {
            assertEquals("showed $showed", Type.systemBars(), PanelBars.hide(lower, showed))
            assertEquals("showed $showed", 0, PanelBars.show(lower, showed))
        }
    }

    @Test fun notKnownYetHidesAll() {
        assertEquals(Type.systemBars(), PanelBars.hide(Display.DEFAULT_DISPLAY, null))
        assertEquals(0, PanelBars.show(Display.DEFAULT_DISPLAY, null))
    }
}
