package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.Binder
import android.os.Parcel
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.access.Rules
import io.github.zahakj.tandem.monitor.Brightness.Of
import io.github.zahakj.tandem.ui.SystemControls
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
    private var level: Float? = 6f
    private var takes = true
    private val host = object : HubHost { override fun close() {}; override fun watch() {} }

    @Before fun screen() { Brightness.device = Brightness.Lower({ level }, { _, l, _ -> if (takes) level = l; takes }); Brightness.readLower(ctx) }

    @After fun back() {
        Settings.System.putInt(ctx.contentResolver, AynKeys.SCREENS, 0)
        Brightness.forget()
        Brightness.device = Brightness.Real
        Brightness.whenAccess = hears
        DeviceLink.shell = shell; DeviceLink.numbers = numbers; DeviceLink.display = display
        DeviceLink.forget()
    }
    private val numbers = DeviceLink.numbers
    private val display = DeviceLink.display
    private val hears = Brightness.whenAccess
    private val shell = DeviceLink.shell

    /** Everything asked before this has been set by then. Never waits longer than that. */
    private fun settle() = assertTrue("still being set", Brightness.settled(5_000))

    /** Sets a level and waits for it; what the one who asked was told. */
    private fun set(of: Of, to: Int): Boolean {
        val said = CountDownLatch(1); var took = true
        Brightness.put(ctx, of, to) { took = it; said.countDown() }
        assertTrue("nobody was told", said.await(5, TimeUnit.SECONDS))
        return took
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
            val raw = Brightness.lit(l.toFloat(), max)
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
        set(Of.Both, 14)
        assertEquals(14f, level)
        set(Of.Top, 3)
        assertEquals(14f, level)
        set(Of.Bottom, 5)
        assertEquals(5f, level)
    }

    @Test fun aScreenTurnedOffStaysDark() {
        Settings.System.putInt(ctx.contentResolver, AynKeys.SCREENS, 1)
        level = 0f
        assertTrue(set(Of.Both, 14))
        assertEquals(0f, level)
        assertNull(Brightness.readLower(ctx))
    }

    /** A bottom screen that takes nothing: the top one still gets its level, and its own level can still be read. */
    @Test fun aRefusalIsToldOnceAndTheTopScreenGoesOn() {
        takes = false
        assertFalse(set(Of.Both, 9))
        assertTrue(Brightness.stuck)
        assertTrue("known by now", set(Of.Both, 16))
        assertEquals(16f, SystemControls.brightnessFine(ctx))
        assertEquals(6f, Brightness.readLower(ctx))
        assertFalse("asked for by itself, it is tried again", set(Of.Bottom, 9))
        takes = true
        ShadowSystemClock.advanceBy(Duration.ofMillis(Brightness.AGAIN_MS))
        assertTrue(set(Of.Both, 9))
        assertEquals(9f, level)
        assertFalse(Brightness.stuck)
    }

    /** A bottom screen that doesn't answer keeps nobody waiting: the top one moves, and of many levels it gets the newest. */
    @Test fun aSlowBottomScreenHoldsUpNothing() {
        val go = CountDownLatch(1); val got = java.util.Collections.synchronizedList(ArrayList<Float>())
        Brightness.device = Brightness.Lower({ level }, { _, l, _ -> go.await(5, TimeUnit.SECONDS); got += l; true })
        for (l in 5..15) Brightness.put(ctx, Of.Both, l)
        val until = System.nanoTime() + 5_000_000_000
        while (SystemControls.brightnessFine(ctx) != 15f && System.nanoTime() < until) Thread.sleep(5)
        assertEquals(15f, SystemControls.brightnessFine(ctx))
        assertTrue("still waiting", got.isEmpty())
        go.countDown()
        settle()
        assertEquals(15f, got.last())
        assertTrue("${got.size} of eleven", got.size <= 2)
    }

    /** What the finger sets is what the slider shows, without falling back onto steps. */
    @Test fun aFingersLevelIsKeptAsFineAsItIs() {
        var l = 1.3f
        while (l < 20f) {
            SystemControls.setBrightnessLevel(ctx, l)
            assertEquals(l, SystemControls.brightnessFine(ctx), if (l < 4f) 0.3f else 0.1f)
            for (d in listOf(0f, DeviceLink.RETROID_DARKEST)) assertEquals(l, DeviceLink.levelOfShare(DeviceLink.shareOf(l, d), d), if (l < 2f) 0.5f else 0.02f)
            l += 0.37f
        }
        for (w in 1..20) {
            SystemControls.setBrightnessLevel(ctx, w)
            assertEquals(w.toFloat(), SystemControls.brightnessFine(ctx))
            for (d in listOf(0f, DeviceLink.RETROID_DARKEST)) assertEquals(w.toFloat(), DeviceLink.levelOfShare(DeviceLink.shareOf(w.toFloat(), d), d))
            assertEquals(w * 5, Brightness.percent(w.toFloat()))
        }
        assertEquals(8, Brightness.step(7.3f, 1, 5))
        assertEquals(7, Brightness.step(7.3f, -1, 5))
    }

    /** As Tandem starts there is no device access yet: the level is read when it comes, not first when a panel opens. */
    @Test fun theLowerScreenIsKnownAsSoonAsDeviceAccessComes() {
        var comes: (() -> Unit)? = null
        Brightness.whenAccess = { comes = it }
        level = null
        Brightness.forget()
        Brightness.start(ctx)
        settle()
        assertNull(Brightness.readLower(ctx))
        level = 6f
        comes!!()
        settle()
        assertEquals(6f, Brightness.lower)
    }

    private fun second() { ShadowDisplayManager.addDisplay("w1240dp-h1080dp-land-mdpi", 2); DeviceLink.forget() }
    private fun set(level: Int) = DeviceLink.setBottomLight(ctx, level.toFloat())

    /** The bottom panel's file, as the shell sees it: [open] says whether it may write there. */
    private inner class File(var raw: Int, val most: Int, var open: Boolean) {
        var wrote = 0
        init {
            DeviceLink.shell = { line ->
                assertTrue("device access lets it through: $line", Rules.shell(listOf("sh", "-c", line)))
                Regex("echo (\\d+) >").find(line)?.let { wrote++; if (open) raw = it.groupValues[1].toInt() }
                if ("cat" in line) "$raw\n$most\n" else ""
            }
        }
    }

    /** Android's display service, with its calls under the numbers [get] and [set]; [says] refuses by throwing. */
    private inner class Service(val get: Int, val set: Int, var now: Float, var says: (() -> Unit)? = null) : Binder() {
        var asked = 0; var screen = -1
        init { DeviceLink.numbers = { asked++; "getBrightness=$get setBrightness=$set\nok\n" }; DeviceLink.display = { this } }
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            data.enforceInterface("android.hardware.display.IDisplayManager")
            assertTrue("no other call: $code", code == get || code == set)
            screen = data.readInt()
            try { says?.invoke() } catch (e: SecurityException) { reply!!.writeException(e); return true }
            if (code == set) { now = data.readFloat(); reply!!.writeNoException() } else { reply!!.writeNoException(); reply.writeFloat(now) }
            return true
        }
    }

    /** A Shizuku that runs as root writes the backlight itself. The shell runs whether or not the panel takes the value, so it is read back. */
    @Config(sdk = [33]) @Test fun theBacklightItselfWhereTheShellMayWriteIt() {
        second()
        val file = File(483, 4095, open = true)
        DeviceLink.numbers = { throw AssertionError("nobody needs Android's numbers here") }
        assertTrue(set(12))
        assertEquals(12, DeviceLink.levelOf(file.raw, 4095))
        assertEquals(12f, DeviceLink.bottomLight(ctx))
        assertTrue("a cover makes it dark", DeviceLink.coverBottom(0))
        assertEquals(0, file.raw)
        assertTrue(set(1))
        assertTrue("never off", file.raw > 0)
        DeviceLink.numbers = { null }
        file.open = false
        assertFalse(set(14))
        assertFalse("still lit is not dark", DeviceLink.coverBottom(0))
    }

    /** The Retroid Pocket Duo on Android 16: everybody reads the file, only Android writes it. Its service sets the light. */
    @Config(sdk = [34]) @Test fun androidsServiceWhereOnlyAndroidMayWrite() {
        second()
        val file = File(1723, 3445, open = false)
        val android = Service(get = 37, set = 36, now = 0.5f)
        assertEquals(14f, DeviceLink.bottomLight(ctx)!!, 0.2f)
        assertTrue(set(10))
        assertEquals(2, android.screen.coerceAtLeast(2))
        assertEquals(10f, DeviceLink.bottomLight(ctx))
        assertEquals("the file is left alone", 0, file.wrote)
        assertTrue("its numbers are asked for once", android.asked == 1)
        assertTrue("never off", set(0) && android.now > 0.005f)
        assertFalse("a cover leaves what Android keeps", DeviceLink.coverBottom(0))
    }

    /** The Thor with its own device access (Android 13, the file shut): the first refusal finds the other way, and it is kept. */
    @Config(sdk = [33]) @Test fun theOtherWayIsFoundWhereTheFirstRefuses() {
        second()
        val file = File(1723, 3445, open = false)
        val android = Service(get = 36, set = 35, now = 0.5f)
        assertTrue(set(8))
        assertEquals(8f, DeviceLink.bottomLight(ctx))
        assertEquals("what the top screen has at that level", 0.16f, android.now, 0.001f)
        val wrote = file.wrote
        assertTrue(set(9))
        assertEquals(wrote, file.wrote)
        assertEquals(1, android.asked)
    }

    @Test fun aServiceThatRefusesOrCantBeFoundIsARefusalAndNoCrash() {
        second()
        File(1723, 3445, open = false)
        Service(37, 36, 0.5f) { throw SecurityException("CONTROL_DISPLAY_BRIGHTNESS") }
        assertFalse(set(9))
        assertEquals("the file still says what it has", 14f, DeviceLink.bottomLight(ctx)!!, 0.2f)
        for (said in listOf(null, "", "failed", "getBrightness=37", "setBrightness=x getBrightness=37")) {
            DeviceLink.forget(); DeviceLink.numbers = { said }
            assertFalse("$said", set(9))
        }
    }

    @Test fun levelsReadBeforeAPressAreOld() {
        val before = Brightness.mark()
        assertTrue(Brightness.fresh(before))
        val writing = CountDownLatch(1)
        val go = CountDownLatch(1)
        Brightness.device = Brightness.Lower({ level }, { _, l, _ -> writing.countDown(); go.await(5, TimeUnit.SECONDS); level = l; true })
        Brightness.put(ctx, Of.Bottom, 9)
        assertTrue(writing.await(5, TimeUnit.SECONDS))
        assertFalse("read before the press", Brightness.fresh(before))
        assertFalse("read while it is being set", Brightness.fresh(Brightness.mark()))
        go.countDown()
        settle()
        assertTrue(Brightness.fresh(Brightness.mark()))
    }

    private fun hub(together: Boolean, top: Int, bottom: Int?, can: Boolean = true) = Hub(ctx, host).apply {
        preview(DeviceState(perf = 0, screens = 0, brightness = top, bottomBrightness = bottom, bottomVolume = 7, canWrite = true, canBright = can, lowerThere = bottom != null, brightTogether = together, brightStep = 10), HubSection.Controls, Spot(1, 0))
    }

    @Test fun theControllerSetsBothWithOnePress() {
        val hub = hub(together = true, top = 10, bottom = 3)
        assertTrue(listOf(HubItem.BottomBrightness) !in hub.rows())
        hub.onPad(Pad.Right)
        settle()
        assertEquals(12, hub.device.brightness)
        assertEquals(12, hub.device.bottomBrightness)
        assertEquals(12f, level)
    }

    @Test fun atTheTopAPressStillBringsTheOtherAlong() {
        val hub = hub(together = true, top = 20, bottom = 3)
        hub.tapStep(HubItem.Brightness, 1)
        settle()
        assertEquals(20f, level)
    }

    @Test fun onItsOwnTheLowerScreenNeverGoesToNothing() {
        val hub = hub(together = false, top = 10, bottom = 2)
        repeat(4) { hub.tapStep(HubItem.BottomBrightness, -1) }
        hub.tapChoice(HubItem.BottomBrightness, 0)
        settle()
        assertEquals(1f, level)
        assertEquals(10, hub.device.brightness)
    }

    /** Refused while the panel is open: it is said, and the slider stays. The next time words stand there. */
    @Test fun noSliderGoesWhileThePanelIsOpen() {
        takes = false
        ShadowDisplayManager.addDisplay("w1240dp-h1080dp-land-mdpi", 2)
        val hub = hub(together = false, top = 10, bottom = 6)
        hub.tapStep(HubItem.BottomBrightness, 1)
        settle()
        val until = System.nanoTime() + 5_000_000_000
        while (hub.device.bottomBrightness != 6 && System.nanoTime() < until) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }
        assertEquals("back to what it has", 6, hub.device.bottomBrightness)
        assertEquals(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_bright_lower_fixed_note), hub.note)
        assertTrue(listOf(HubItem.BottomBrightness) in hub.rows())
        assertNull(hub.lowerSays())
        hub.opened(withController = true)
        hub.open(HubSection.Controls)
        assertTrue(listOf(HubItem.BottomBrightness) !in hub.rows())
    }

    /** Where Android lets Tandem set nothing, the Monitor says what is missing instead of moving a slider for nothing. */
    @Test fun aTopScreenThatCantBeSetSaysSo() {
        val hub = hub(together = false, top = 10, bottom = 6, can = false)
        hub.tapStep(HubItem.Brightness, 1)
        assertEquals(10, hub.device.brightness)
        assertTrue(hub.note != null)
    }

    @Test fun nothingChangesUntilItIsChosen() {
        assertEquals(false, MonitorSettings().brightTogether)
        assertEquals(5, MonitorSettings().brightStep)
        assertEquals(MonitorSettings(brightTogether = true, brightStep = 10), MonitorPrefs.decode(MonitorPrefs.encode(MonitorSettings(brightTogether = true, brightStep = 10))))
    }
}
