package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

/** The middle button's contract (MiddleButton.kt): every state × every press, and the sequences that went wrong. */
class MiddleMachineTest {
    private fun run(start: Bottom, vararg presses: Press): Bottom = presses.fold(start) { now, p -> MiddleMachine.after(MiddleMachine.act(p, now)) }

    @Test fun everyStateAndPress() {
        assertEquals(BottomAct.OpenCompanion, MiddleMachine.act(Press.Tap, Bottom.Base))
        assertEquals(BottomAct.CloseCompanion, MiddleMachine.act(Press.Tap, Bottom.Companion))
        assertEquals(BottomAct.ScreenOff, MiddleMachine.act(Press.Hold, Bottom.Base))
        assertEquals(BottomAct.ScreenOff, MiddleMachine.act(Press.Hold, Bottom.Companion))
        assertEquals(BottomAct.ScreenOn, MiddleMachine.act(Press.Tap, Bottom.Off))
        assertEquals(BottomAct.ScreenOn, MiddleMachine.act(Press.Hold, Bottom.Off))
    }

    @Test fun clicksOnlySwapNeverDarken() {
        // A click, a double click, a burst: only ever Base ⇄ Companion.
        assertEquals(Bottom.Companion, run(Bottom.Base, Press.Tap))
        assertEquals(Bottom.Base, run(Bottom.Base, Press.Tap, Press.Tap))
        assertEquals(Bottom.Companion, run(Bottom.Base, Press.Tap, Press.Tap, Press.Tap))
        for (n in 1..12) {
            val end = run(Bottom.Base, *Array(n) { Press.Tap })
            assertEquals(if (n % 2 == 1) Bottom.Companion else Bottom.Base, end)
        }
    }

    @Test fun holdOffAndAnyPressBack() {
        assertEquals(Bottom.Off, run(Bottom.Base, Press.Hold))
        assertEquals(Bottom.Off, run(Bottom.Companion, Press.Hold))
        // Hold again: on. Hold then click: on (the click wakes, it doesn't also open the companion).
        assertEquals(Bottom.Base, run(Bottom.Base, Press.Hold, Press.Hold))
        assertEquals(Bottom.Base, run(Bottom.Base, Press.Hold, Press.Tap))
        // Click after screen-off woke it: the next click opens the companion again.
        assertEquals(Bottom.Companion, run(Bottom.Base, Press.Hold, Press.Tap, Press.Tap))
    }

    @Test fun aHoldDuringAClickAndAClickDuringTheAnimation() {
        // A press is a tap or a hold once released (MiddlePress): a long one during an open is a hold, and darkens.
        assertEquals(Bottom.Off, run(Bottom.Base, Press.Tap, Press.Hold))
        // Decided from what shows now: the panel counts as up from the moment it starts to come in, so a click while
        // it animates closes it, and one while it leaves opens it again.
        assertEquals(Bottom.Base, run(Bottom.Companion, Press.Tap))
        assertEquals(Bottom.Companion, run(Bottom.Base, Press.Tap))
    }

    @Test fun aLostDownIsNeverAHold() {
        val p = MiddlePress()
        assertEquals(null, p.event(MiddleExtras.DOWN, 1_000))
        // Its up came 6 s later (a release seen after a lost one): a tap, so no accidental screen-off.
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 7_000))
        // Rapid double click.
        assertEquals(null, p.event(MiddleExtras.DOWN, 8_000))
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 8_080))
        assertEquals(null, p.event(MiddleExtras.DOWN, 8_150))
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 8_230))
        // A deliberate hold.
        assertEquals(null, p.event(MiddleExtras.DOWN, 10_000))
        assertEquals(Press.Hold, p.event(MiddleExtras.UP, 11_000))
    }

    /** A tap before the screen is off brings it back, and the hold's late answer changes nothing any more. */
    @Test fun aTapWhileTheScreenIsTurnedOff() {
        val turn = ScreenTurn()
        fun now() = if (turn.busy) Bottom.Off else Bottom.Base
        assertEquals(BottomAct.ScreenOff, MiddleMachine.act(Press.Hold, now()))
        val off = turn.begin()
        assertEquals(BottomAct.ScreenOn, MiddleMachine.act(Press.Tap, now()))
        val on = turn.begin()
        assertEquals(false, turn.done(off))
        assertEquals(Bottom.Off, now())
        assertEquals(true, turn.done(on))
        assertEquals(BottomAct.OpenCompanion, MiddleMachine.act(Press.Tap, now()))
    }

    /** The backlight's jobs run late and one after another: whatever the order, a screen with nothing over it is lit as before. */
    @Test fun theBacklightAfterAQuickTap() {
        var level = 7
        val said = ArrayList<Int>()
        val light = CoverLight({ level }, { level = it; said += it })
        val jobs = ArrayDeque<() -> Unit>()
        fun window(there: Boolean) { light.covered = there; jobs.addLast { light.settle() } }
        // Off and on again before the first job has its turn: nothing to do for either.
        window(true); window(false)
        while (jobs.isNotEmpty()) jobs.removeFirst()()
        assertEquals(7, level); assertEquals(emptyList<Int>(), said)
        // On again between the two.
        window(true); jobs.removeFirst()(); assertEquals(0, level)
        window(false); window(true); window(false)
        while (jobs.isNotEmpty()) jobs.removeFirst()()
        assertEquals(7, level)
        // And the next hold still knows what to put back.
        window(true); window(true)
        while (jobs.isNotEmpty()) jobs.removeFirst()()
        assertEquals(0, level)
        window(false); jobs.removeFirst()()
        assertEquals(7, level)
    }
}
