package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A Retroid's own monitor button and what its panel makes of it (RetroidPanel.kt). */
class RetroidPanelTest {
    private fun event(down: Boolean, long: Boolean) = MiddleExtras.action(mapOf("key_action_down" to down, "key_isLongPress" to long))

    @Test fun aShortPressAsTheHandheldSendsItIsATap() {
        val p = MiddlePress()
        assertNull(p.event(event(down = true, long = false), 1_000))
        assertEquals(Press.Tap, p.event(event(down = false, long = false), 1_120))
    }

    @Test fun aHeldPressIsAHoldAndItsReleaseIsNothingThoughItSaysNoLongPress() {
        val p = MiddlePress()
        assertNull(p.event(event(down = true, long = false), 1_000))
        assertEquals(Press.Hold, p.event(event(down = true, long = true), 1_450))
        assertNull(p.event(event(down = false, long = false), 1_900))
        // The next short one is a tap again.
        assertNull(p.event(event(down = true, long = false), 3_000))
        assertEquals(Press.Tap, p.event(event(down = false, long = false), 3_100))
    }

    @Test fun twoTapsAreTandemsAndAThirdStartsOver() {
        val d = DoubleTap(500)
        assertFalse(d.tap(1_000))
        assertTrue(d.tap(1_400))
        assertFalse(d.tap(1_600))
        assertFalse(d.tap(3_000))
        assertTrue(d.tap(3_500))
    }

    private val panel = "mCurrentFocus=Window{1a2b u0 com.retroidpocket.dualscreen.assistant}"

    @Test fun backGoesOnlyToRetroidsPanelAndToItsScreen() {
        val open = """
            |  Display: mDisplayId=0 (organized)
            |  mCurrentFocus=Window{9 u0 com.example.game/com.example.game.Main}
            |  Display: mDisplayId=4 (organized)
            |  $panel
        """.trimMargin()
        assertEquals(4, RetroidPanel.focused(open))
        // Its app, another window, or nothing read: no Back at all.
        assertNull(RetroidPanel.focused(open.replace("assistant}", "assistant/com.retroidpocket.dualscreen.assistant.activities.MainActivity}")))
        assertNull(RetroidPanel.focused("  Display: mDisplayId=4\n  mCurrentFocus=null"))
        assertNull(RetroidPanel.focused(null))
        // A screen it can't tell gets none either.
        assertNull(RetroidPanel.focused(panel))
    }
}
