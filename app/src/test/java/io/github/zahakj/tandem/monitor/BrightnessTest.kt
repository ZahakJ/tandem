package io.github.zahakj.tandem.monitor

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.access.Rules
import io.github.zahakj.tandem.monitor.Brightness.Of
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Brightness of one screen, two, or both together (Brightness.kt): its steps, its ends, and never a black lower screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrightnessTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    /** The lower screen's level, and whether it takes a new one. */
    private var level: Int? = 6
    private var takes = true
    private val host = object : HubHost { override fun close() {}; override fun watch() {} }

    @Before fun screen() { Brightness.device = Brightness.Lower({ level }, { _, l -> if (takes) level = l; takes }) }

    @After fun back() {
        Settings.System.putInt(ctx.contentResolver, AynKeys.SCREENS, 0)
        Brightness.forget()
        Brightness.device = Brightness.Real
        Brightness.whenAccess = hears
        DeviceLink.shell = shell
    }
    private val hears = Brightness.whenAccess
    private val shell = DeviceLink.shell

    private fun settle() {
        val done = CountDownLatch(1)
        // Everything asked before this has been set by then.
        Brightness.put(ctx, Of.Top, 10) { done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS))
    }

    @Test fun stepsLandOnWholeStepsAndStopAtTheEnds() {
        assertEquals(8, Brightness.step(7, 1, 5))
        assertEquals(6, Brightness.step(7, -1, 5))
        // 35 % with steps of 10: 40 and 30, not 45 and 25.
        assertEquals(8, Brightness.step(7, 1, 10))
        assertEquals(6, Brightness.step(7, -1, 10))
        assertEquals(20, Brightness.step(19, 1, 10))
        assertEquals(20, Brightness.step(20, 1, 10))
        for (p in Brightness.STEPS) {
            assertEquals(1, Brightness.step(2, -1, p))
            assertEquals("the lowest stays lit", 1, Brightness.step(1, -1, p))
            assertTrue("back up from a screen left at 0", Brightness.step(0, 1, p) >= 1)
        }
        assertEquals("down to 5 % and up again is 10 %", 2, Brightness.step(Brightness.step(2, -1, 10), 1, 10))
    }

    @Test fun theLowestLevelIsLitAndReadsAsItself() {
        for (max in listOf(255, 1023, 4095)) for (l in 0..Brightness.MOST) {
            val raw = Brightness.lit(l, max)
            assertTrue("$l of $max", raw >= 1 && raw >= (max * 0.005f).toInt())
            if (l >= 1 && max > 255) assertEquals("$l of $max", l, DeviceLink.levelOf(raw, max))
        }
    }

    @Test fun oneSliderWhereThereIsOneScreen() {
        assertEquals(listOf(Of.Top), Brightness.of(together = false, lower = null))
        assertEquals(listOf(Of.Top), Brightness.of(together = true, lower = null))
        assertEquals(listOf(Of.Both), Brightness.of(together = true, lower = 4))
        assertEquals(listOf(Of.Top, Of.Bottom), Brightness.of(together = false, lower = 4))
    }

    @Test fun togetherTheLowerScreenFollowsAndOnItsOwnItDoesNot() {
        Brightness.set(ctx, Of.Both, 14)
        assertEquals(14, level)
        Brightness.set(ctx, Of.Top, 3)
        assertEquals(14, level)
        Brightness.set(ctx, Of.Bottom, 5)
        assertEquals(5, level)
    }

    @Test fun aScreenTurnedOffStaysDark() {
        Settings.System.putInt(ctx.contentResolver, AynKeys.SCREENS, 1)
        level = 0
        Brightness.set(ctx, Of.Both, 14)
        assertEquals(0, level)
        assertNull(Brightness.readLower(ctx))
    }

    @Test fun aSliderThatDoesNothingGoes() {
        takes = false
        Brightness.set(ctx, Of.Bottom, 9)
        assertEquals(6, Brightness.readLower(ctx))
        Brightness.set(ctx, Of.Bottom, 9)
        assertNull(Brightness.readLower(ctx))
    }

    @Test fun aSliderComesBackOnceItsScreenTakesALevelAgain() {
        takes = false
        repeat(2) { Brightness.set(ctx, Of.Bottom, 9) }
        assertNull(Brightness.readLower(ctx))
        takes = true
        ShadowSystemClock.advanceBy(Duration.ofMillis(Brightness.AGAIN_MS))
        assertEquals(6, Brightness.readLower(ctx))
        Brightness.set(ctx, Of.Bottom, 9)
        assertEquals(9, level)
    }

    /** As Tandem starts there is no device access yet: the level is read when it comes, not first when a panel opens. */
    @Test fun theLowerScreenIsKnownAsSoonAsDeviceAccessComes() {
        var comes: (() -> Unit)? = null
        Brightness.whenAccess = { comes = it }
        level = null
        Brightness.start(ctx)
        settle()
        assertNull(Brightness.readLower(ctx))
        level = 6
        comes!!()
        settle()
        assertEquals(6, Brightness.lower)
        assertEquals(listOf(Of.Top, Of.Bottom), Brightness.of(together = false, lower = Brightness.lower))
    }

    /** The real backlight: the shell runs whether or not the panel takes the value, so it is read back. */
    @Test fun aRefusedBacklightWriteDoesNotCountAsDone() {
        ShadowDisplayManager.addDisplay("w1240dp-h1080dp-land-mdpi", 2)
        var raw = 483
        var open = true
        DeviceLink.shell = { line ->
            assertTrue("device access lets it through: $line", Rules.shell(listOf("sh", "-c", line)))
            Regex("echo (\\d+) >").find(line)?.let { if (open) raw = it.groupValues[1].toInt() }
            if ("cat" in line) "$raw\n4095\n" else ""
        }
        assertTrue(DeviceLink.setBottomBrightness(ctx, 12, lit = true))
        assertEquals(12, DeviceLink.levelOf(raw, 4095))
        assertTrue("a cover makes it dark", DeviceLink.setBottomBrightness(ctx, 0))
        assertEquals(0, raw)
        assertTrue(DeviceLink.setBottomBrightness(ctx, 1, lit = true))
        assertTrue("never off", raw > 0)
        open = false
        assertFalse(DeviceLink.setBottomBrightness(ctx, 14, lit = true))
        assertFalse("still lit is not dark", DeviceLink.setBottomBrightness(ctx, 0))
        // The whole way: two refusals and the slider goes.
        Brightness.device = Brightness.Lower({ DeviceLink.bottomBrightness(it) }, { c, l -> DeviceLink.setBottomBrightness(c, l, lit = true) })
        assertEquals(1, Brightness.readLower(ctx))
        repeat(2) { assertFalse(Brightness.set(ctx, Of.Bottom, 14)) }
        assertNull(Brightness.readLower(ctx))
    }

    @Test fun levelsReadBeforeAPressAreOld() {
        val before = Brightness.mark()
        assertTrue(Brightness.fresh(before))
        val writing = CountDownLatch(1)
        val go = CountDownLatch(1)
        Brightness.device = Brightness.Lower({ level }, { _, l -> writing.countDown(); go.await(5, TimeUnit.SECONDS); level = l; true })
        Brightness.put(ctx, Of.Bottom, 9)
        assertTrue(writing.await(5, TimeUnit.SECONDS))
        assertFalse("read before the press", Brightness.fresh(before))
        assertFalse("read while it is being set", Brightness.fresh(Brightness.mark()))
        go.countDown()
        settle()
        assertTrue(Brightness.fresh(Brightness.mark()))
    }

    private fun hub(together: Boolean, top: Int, bottom: Int?) = Hub(ctx, host).apply {
        preview(DeviceState(perf = 0, screens = 0, brightness = top, bottomBrightness = bottom, bottomVolume = 7, canWrite = true, brightTogether = together, brightStep = 10), HubSection.Controls, Spot(1, 0))
    }

    @Test fun theControllerSetsBothWithOnePress() {
        val hub = hub(together = true, top = 10, bottom = 3)
        assertTrue(listOf(HubItem.BottomBrightness) !in hub.rows())
        hub.onPad(Pad.Right)
        settle()
        assertEquals(12, hub.device.brightness)
        assertEquals(12, hub.device.bottomBrightness)
        assertEquals(12, level)
    }

    @Test fun atTheTopAPressStillBringsTheOtherAlong() {
        val hub = hub(together = true, top = 20, bottom = 3)
        hub.tapStep(HubItem.Brightness, 1)
        settle()
        assertEquals(20, level)
    }

    @Test fun onItsOwnTheLowerScreenNeverGoesToNothing() {
        val hub = hub(together = false, top = 10, bottom = 2)
        repeat(4) { hub.tapStep(HubItem.BottomBrightness, -1) }
        hub.tapChoice(HubItem.BottomBrightness, 0)
        settle()
        assertEquals(1, level)
        assertEquals(10, hub.device.brightness)
    }

    @Test fun nothingChangesUntilItIsChosen() {
        assertEquals(false, MonitorSettings().brightTogether)
        assertEquals(5, MonitorSettings().brightStep)
        assertEquals(MonitorSettings(brightTogether = true, brightStep = 10), MonitorPrefs.decode(MonitorPrefs.encode(MonitorSettings(brightTogether = true, brightStep = 10))))
    }
}
