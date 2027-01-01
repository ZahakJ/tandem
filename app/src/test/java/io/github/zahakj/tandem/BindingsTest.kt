package io.github.zahakj.tandem

import io.github.zahakj.tandem.ChordEngine.Out
import io.github.zahakj.tandem.ui.Prompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which button does what (Bindings.kt): storing, conflicts and swaps, presses into commands, capture and labels. */
class BindingsTest {
    private val defaults = Bindings.defaults

    @Test fun bindingsSurviveTheirWayThroughControllersJson() {
        for (b in listOf(Binding.of(Pad.A), Binding.of(Pad.Select, Pad.R1, Pad.L1), Binding.hold(Pad.Start), Binding.of(Pad.Home))) {
            assertEquals(b, Binding.parse(b.serialize()))
        }
        assertEquals("L1+R1+Select", Binding.of(Pad.Select, Pad.R1, Pad.L1).serialize())
        assertEquals("hold:Start", Binding.hold(Pad.Start).serialize())
        assertNull(Binding.parse("Q"))
        assertNull(Binding.parse("hold:L1+R1"))
        assertNull(Binding.parse(""))
    }

    @Test fun onlyChangesAreStoredAndBadEntriesFallBack() {
        assertEquals(emptyMap<String, String>(), Bindings.stored(defaults))
        val changed = defaults + (Command.Favourite to Binding.hold(Pad.L3)) + (Command.Surprise to null)
        val stored = Bindings.stored(changed)
        assertEquals(mapOf("Favourite" to "hold:L3", "Surprise" to ""), stored)
        assertEquals(changed, Bindings.resolve(stored))
        // Something unreadable, or a command that no longer exists, leaves the defaults.
        assertEquals(defaults, Bindings.resolve(mapOf("Options" to "Nonsense", "Gone" to "A")))
        assertEquals(2, Bindings.changed(changed))
    }

    @Test fun favoriteIsOnTheRightStickHeldInANewSetupOnly() {
        val e = engine()
        assertEquals(emptyList<Out>(), e.down(Pad.R3, 0))
        assertEquals(listOf(fire(Command.Favourite)), e.tick(500))
        assertEquals(emptyList<Out>(), e.up(Pad.R3, 700))
        // Tapped, it still reads the story.
        e.down(Pad.R3, 1000)
        assertEquals(listOf(fire(Command.Story)), e.up(Pad.R3, 1100))
        fun map(s: io.github.zahakj.tandem.data.ControllerSettings, first: Boolean) = Bindings.resolve(s.settled(first).bindings)
        val none = io.github.zahakj.tandem.data.ControllerSettings()
        assertEquals(Binding.hold(Pad.R3), map(none, true)[Command.Favourite])
        // A setup from before: no button, R3 acts on the way down as it did, and nothing says it was changed.
        val old = map(none, false)
        assertNull(old[Command.Favourite])
        assertEquals(listOf(fire(Command.Story)), engine(old).down(Pad.R3, 0))
        assertEquals(0, Bindings.changed(old))
        // What the player gave it stays, and settling happens once.
        val chosen = none.copy(bindings = mapOf("Favourite" to "hold:L3"))
        assertEquals(Binding.hold(Pad.L3), map(chosen, false)[Command.Favourite])
        assertEquals(none.settled(true), none.settled(true).settled(false))
    }

    @Test fun sidePanelAndPageDownShareR2WithoutClashing() {
        assertEquals(listOf(Command.PageDown, Command.SidePanel), Bindings.commands(defaults, Binding.of(Pad.R2)))
        assertEquals(emptyList<Command>(), Bindings.conflicts(defaults, Command.SidePanel, Binding.of(Pad.R2)))
        // Anything else wanting R2 takes it from both.
        assertEquals(listOf(Command.PageDown, Command.SidePanel), Bindings.conflicts(defaults, Command.Favourite, Binding.of(Pad.R2)))
    }

    @Test fun aFreeButtonIsSimplyTaken() {
        // Every button has a tap of its own by default; a hold nothing uses is free.
        val plan = Bindings.plan(defaults, Command.Favourite, Binding.hold(Pad.L3))
        assertEquals(Binding.hold(Pad.L3), (plan as Bindings.Plan.Done).map[Command.Favourite])
    }

    @Test fun aTakenButtonIsOfferedAsASwap() {
        val plan = Bindings.plan(defaults, Command.Options, Binding.of(Pad.X)) as Bindings.Plan.Swap
        assertEquals(listOf(Command.Action), plan.others)
        assertEquals(Binding.of(Pad.X), plan.map[Command.Options])
        assertEquals(Binding.of(Pad.Y), plan.map[Command.Action])
    }

    @Test fun theSameBindingChangesNothing() {
        assertEquals(Bindings.Plan.Same, Bindings.plan(defaults, Command.Open, Binding.of(Pad.A)))
    }

    @Test fun openAndBackNeedASingleButtonThatNothingWaitsOn() {
        assertTrue(Bindings.plan(defaults, Command.Open, Binding.of(Pad.A, Pad.B)) is Bindings.Plan.Refused)
        assertTrue(Bindings.plan(defaults, Command.Back, Binding.hold(Pad.B)) is Bindings.Plan.Refused)
        // L1 is part of the hidden-games chord, whose shoulders wait for the third button.
        assertTrue(Bindings.plan(defaults, Command.Open, Binding.of(Pad.L1)) is Bindings.Plan.Refused)
        // And A can't join a chord while it opens things.
        assertTrue(Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.A, Pad.R3)) is Bindings.Plan.Refused)
    }

    @Test fun openAndBackAreNeverLeftWithoutAButton() {
        // Favourite has no button to give Open in exchange.
        assertTrue(Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.A)) is Bindings.Plan.Refused)
        assertTrue(Bindings.plan(defaults, Command.Back, null) is Bindings.Plan.Refused)
        // A command that has one can swap with Open.
        val swap = Bindings.plan(defaults, Command.Options, Binding.of(Pad.A)) as Bindings.Plan.Swap
        assertEquals(Binding.of(Pad.Y), swap.map[Command.Open])
    }

    @Test fun aSwapTheOtherCommandCantUseIsRefused() {
        // Open would get the hidden-games chord.
        assertTrue(Bindings.plan(defaults, Command.Hidden, Binding.of(Pad.A)) is Bindings.Plan.Refused)
    }

    @Test fun chordsInsideOtherChordsAreRefused() {
        assertTrue(Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.L1, Pad.R1)) is Bindings.Plan.Refused)
        assertTrue(Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.L1, Pad.R1, Pad.Select, Pad.Start)) is Bindings.Plan.Refused)
        assertTrue(Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.L1, Pad.R3)) is Bindings.Plan.Done)
    }

    @Test fun takingAButtonAwayLeavesNothingBound() {
        val m = (Bindings.plan(defaults, Command.Surprise, null) as Bindings.Plan.Done).map
        assertNull(m[Command.Surprise])
    }

    @Test fun resetPutsACommandBackSwappingIfNeeded() {
        val moved = (Bindings.plan(defaults, Command.Options, Binding.of(Pad.X)) as Bindings.Plan.Swap).map
        val back = Bindings.resetPlan(moved, Command.Options) as Bindings.Plan.Swap
        assertEquals(defaults, back.map)
    }

    @Test fun theOldSwapSettingsAreBindings() {
        val ab = Bindings.swap(defaults, Command.Open, Command.Back, true)
        assertEquals(Binding.of(Pad.B), ab[Command.Open])
        assertEquals(Binding.of(Pad.A), ab[Command.Back])
        assertTrue(Bindings.swapped(ab, Command.Open, Command.Back))
        assertEquals(defaults, Bindings.swap(ab, Command.Open, Command.Back, false))
        val xy = Bindings.swap(defaults, Command.Options, Command.Action, true)
        assertEquals(Binding.of(Pad.X), xy[Command.Options])
        assertEquals(Binding.of(Pad.Y), xy[Command.Action])
    }

    @Test fun everyButtonCommandArrivesAsItsOwnLogicalButton() {
        for (c in Command.entries.filter { it.kind == Command.Kind.Button }) {
            val carrier = c.carrier
            assertNotNull(carrier)
            assertEquals(c, carrier!!.command)
        }
    }

    // The engine: presses, holds and chords into commands.

    private fun engine(map: Map<Command, Binding?> = defaults) = ChordEngine({ map }, holdMs = 500)
    private fun fire(vararg c: Command) = Out.Fire(c.toList())

    @Test fun aPlainButtonFiresOnTheWayDown() {
        val e = engine()
        assertEquals(listOf(fire(Command.Options)), e.down(Pad.Y, 0))
        assertEquals(emptyList<Out>(), e.up(Pad.Y, 50))
    }

    @Test fun aHeldButtonGoesOnWithItsTapOnlyOnItsOwn() {
        val e = engine()
        e.down(Pad.X, 0)
        assertTrue(e.goesOn(Pad.X, Command.Action))
        assertFalse(e.goesOn(Pad.X, Command.Options))
        assertEquals(emptyList<Out>(), e.up(Pad.X, 900))
        assertFalse(e.goesOn(Pad.X, Command.Action))
        e.down(Pad.X, 1000); e.down(Pad.Y, 1010)
        assertFalse(e.goesOn(Pad.X, Command.Action))
    }

    @Test fun openAndBackPassTheirKeysThrough() {
        val e = engine()
        assertEquals(listOf(Out.Pass(Command.Open, Pad.A, true)), e.down(Pad.A, 0))
        assertEquals(listOf(Out.Pass(Command.Open, Pad.A, false)), e.up(Pad.A, 900))
        val swapped = engine(Bindings.swap(defaults, Command.Open, Command.Back, true))
        assertEquals(listOf(Out.Pass(Command.Back, Pad.A, true)), swapped.down(Pad.A, 0))
    }

    @Test fun selectTapsOnReleaseAndHoldsForTheSwitcher() {
        val e = engine()
        assertEquals(emptyList<Out>(), e.down(Pad.Select, 0))
        assertEquals(listOf(fire(Command.Surprise)), e.up(Pad.Select, 100))
        e.down(Pad.Select, 1000)
        assertEquals(1500L, e.deadline)
        assertEquals(listOf(fire(Command.Switcher)), e.tick(1500))
        assertEquals(emptyList<Out>(), e.up(Pad.Select, 1700))
    }

    @Test fun selectAndStartTogetherOpenTheSwitcherAndNeitherTaps() {
        val e = engine()
        e.down(Pad.Select, 0)
        assertEquals(listOf(fire(Command.SwitcherChord)), e.down(Pad.Start, 30))
        assertEquals(emptyList<Out>(), e.tick(600))
        assertEquals(emptyList<Out>(), e.up(Pad.Start, 700))
        assertEquals(emptyList<Out>(), e.up(Pad.Select, 710))
    }

    @Test fun theHiddenChordFiresOnceAndTheShouldersDontPage() {
        val e = engine()
        assertEquals(emptyList<Out>(), e.down(Pad.L1, 0))
        assertEquals(emptyList<Out>(), e.down(Pad.R1, 10))
        assertEquals(listOf(fire(Command.Hidden)), e.down(Pad.Select, 20))
        for (p in listOf(Pad.Select, Pad.R1, Pad.L1)) assertEquals(emptyList<Out>(), e.up(p, 100))
        // A shoulder alone still pages, when it is let go.
        e.down(Pad.R1, 200)
        assertEquals(listOf(fire(Command.Next)), e.up(Pad.R1, 260))
    }

    @Test fun aHeldShoulderRepeatsAndItsReleaseAddsNothing() {
        val e = engine()
        assertEquals(emptyList<Out>(), e.down(Pad.R1, 0))
        assertEquals(ChordEngine.REPEAT_DELAY_MS, e.deadline)
        assertEquals(emptyList<Out>(), e.tick(ChordEngine.REPEAT_DELAY_MS - 1))
        assertEquals(listOf(Out.Fire(listOf(Command.Next), repeat = true)), e.tick(ChordEngine.REPEAT_DELAY_MS))
        val next = ChordEngine.REPEAT_DELAY_MS + ChordEngine.REPEAT_EVERY_MS
        assertEquals(next, e.deadline)
        assertEquals(listOf(Out.Fire(listOf(Command.Next), repeat = true)), e.tick(next))
        assertEquals(emptyList<Out>(), e.up(Pad.R1, next + 30))
        assertNull(e.deadline)
        // A quick press is still one page, on its release.
        e.down(Pad.L1, 2000)
        assertEquals(listOf(fire(Command.Previous)), e.up(Pad.L1, 2100))
    }

    @Test fun theHiddenChordStopsARepeatAndStillFires() {
        val e = engine()
        e.down(Pad.L1, 0)
        assertEquals(1, e.tick(ChordEngine.REPEAT_DELAY_MS).size)
        assertEquals(emptyList<Out>(), e.down(Pad.R1, 600))
        assertNull(e.deadline)
        assertEquals(listOf(fire(Command.Hidden)), e.down(Pad.Select, 620))
        assertEquals(emptyList<Out>(), e.tick(5000))
        for (p in listOf(Pad.Select, Pad.R1, Pad.L1)) assertEquals(emptyList<Out>(), e.up(p, 700))
    }

    @Test fun theHiddenChordPressedSlowlyNeverPages() {
        val e = engine()
        assertEquals(emptyList<Out>(), e.down(Pad.L1, 0))
        assertEquals(emptyList<Out>(), e.down(Pad.R1, 300))
        for (t in 300L..2000L step 50) assertEquals(emptyList<Out>(), e.tick(t))
        assertEquals(listOf(fire(Command.Hidden)), e.down(Pad.Select, 2000))
        for (p in listOf(Pad.L1, Pad.Select, Pad.R1)) assertEquals(emptyList<Out>(), e.up(p, 2200))
    }

    @Test fun aHeldShoulderStopsAsItIsLetGo() {
        val e = engine()
        e.down(Pad.L1, 0)
        e.tick(ChordEngine.REPEAT_DELAY_MS)
        assertEquals(emptyList<Out>(), e.up(Pad.L1, ChordEngine.REPEAT_DELAY_MS + 10))
        for (t in 460L..2000L step 50) assertEquals(emptyList<Out>(), e.tick(t))
    }

    @Test fun onlyPagingRepeats() {
        // Select waits for its release too (the switcher), but holding it is the switcher, not a repeat.
        val e = engine()
        e.down(Pad.Select, 0)
        assertEquals(listOf(fire(Command.Switcher)), e.tick(500))
    }

    @Test fun sharedButtonsFireTogether() {
        assertEquals(listOf(fire(Command.PageDown, Command.SidePanel)), engine().down(Pad.R2, 0))
    }

    @Test fun anUnboundButtonGoesOnAsItIs() {
        val e = engine(defaults + (Command.Search to null))
        assertEquals(listOf(Out.Unbound(Pad.L3, true)), e.down(Pad.L3, 0))
        assertEquals(listOf(Out.Unbound(Pad.L3, false)), e.up(Pad.L3, 20))
    }

    @Test fun aReboundCommandMovesWithItsButton() {
        val map = (Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.L3, Pad.R3)) as Bindings.Plan.Done).map
        val e = engine(map)
        e.down(Pad.L3, 0)
        assertEquals(listOf(fire(Command.Favourite)), e.down(Pad.R3, 10))
        assertEquals(emptyList<Out>(), e.up(Pad.L3, 50))
        assertEquals(emptyList<Out>(), e.up(Pad.R3, 60))
        // L3 alone, now part of a chord, waits for its release: only then is it Search, its own tap.
        assertEquals(emptyList<Out>(), e.down(Pad.L3, 100))
        assertEquals(listOf(fire(Command.Search)), e.up(Pad.L3, 150))
    }

    // Search on the left stick's click, and everything that goes before it.

    @Test fun searchIsOnTheLeftStickClick() {
        assertEquals(Binding.of(Pad.L3), defaults[Command.Search])
        assertEquals(Button.Search, Command.Search.carrier)
        val e = engine()
        assertEquals(listOf(fire(Command.Search)), e.down(Pad.L3, 0))
        assertEquals(emptyList<Out>(), e.up(Pad.L3, 20))
    }

    @Test fun aButtonSomebodyChoseWinsOverADefaultAddedLater() {
        // L3 was given to Favourite before Search had a default there: it stays Favourite's alone, and Search has no button.
        val map = Bindings.resolve(mapOf("Favourite" to "L3"))
        assertEquals(Binding.of(Pad.L3), map[Command.Favourite])
        assertNull(map[Command.Search])
        assertEquals(listOf(Command.Favourite), Bindings.commands(map, Binding.of(Pad.L3)))
        assertEquals(listOf(fire(Command.Favourite)), engine(map).down(Pad.L3, 0))
        // The same for a default command moved there (Options on L3), and for R3, which Read the story has by default.
        assertNull(Bindings.resolve(mapOf("Options" to "L3"))[Command.Search])
        assertNull(Bindings.resolve(mapOf("Clip" to "R3"))[Command.Story])
        // Search is still there to be given another button, and stays where it is put.
        val moved = (Bindings.plan(map, Command.Search, Binding.of(Pad.L1, Pad.L3)) as Bindings.Plan.Done).map
        assertEquals(moved, Bindings.resolve(Bindings.stored(moved)))
        // Nothing chosen on L3: the default stands, whatever else was changed; buttons that share by design still share.
        val other = Bindings.resolve(mapOf("Favourite" to "hold:Select", "Switcher" to ""))
        assertEquals(Binding.of(Pad.L3), other[Command.Search])
        assertEquals(listOf(Command.PageDown, Command.SidePanel), Bindings.commands(other, Binding.of(Pad.R2)))
    }

    @Test fun aChordOrAHoldWithL3GoesBeforeSearch() {
        // A chord with L3: pressed together it is the chord, and Search never fires.
        val chord = (Bindings.plan(defaults, Command.Screenshot, Binding.of(Pad.L3, Pad.R1)) as Bindings.Plan.Done).map
        var e = engine(chord)
        assertEquals(emptyList<Out>(), e.down(Pad.L3, 0))
        assertEquals(listOf(fire(Command.Screenshot)), e.down(Pad.R1, 30))
        assertEquals(emptyList<Out>(), e.up(Pad.R1, 60))
        assertEquals(emptyList<Out>(), e.up(Pad.L3, 70))
        // A hold on L3: held it is the hold, tapped it is Search, on the release.
        val hold = (Bindings.plan(defaults, Command.Clip, Binding.hold(Pad.L3)) as Bindings.Plan.Done).map
        e = engine(hold)
        assertEquals(emptyList<Out>(), e.down(Pad.L3, 0))
        assertEquals(listOf(fire(Command.Clip)), e.tick(500))
        assertEquals(emptyList<Out>(), e.up(Pad.L3, 600))
        assertEquals(emptyList<Out>(), e.down(Pad.L3, 1000))
        assertEquals(listOf(fire(Command.Search)), e.up(Pad.L3, 1100))
        // L3 given to another command on its own: the two trade, so Search moves to where Favorite was, R3 held.
        val swap = Bindings.plan(defaults, Command.Favourite, Binding.of(Pad.L3)) as Bindings.Plan.Swap
        assertEquals(listOf(Command.Search), swap.others)
        assertEquals(Binding.hold(Pad.R3), swap.map[Command.Search])
        assertEquals(listOf(fire(Command.Favourite)), engine(swap.map).down(Pad.L3, 0))
    }

    @Test fun theControllerHomeButtonPassesThrough() {
        assertEquals(listOf(Out.Pass(Command.ControllerHome, Pad.Home, true)), engine().down(Pad.Home, 0))
    }

    // Capture on the rebind page.

    @Test fun captureMakesButtonsChordsAndHolds() {
        val c = ChordCapture(holdMs = 500)
        c.down(Pad.X, 0)
        assertEquals(Binding.of(Pad.X), c.up(Pad.X, 100))
        c.down(Pad.L1, 200)
        c.down(Pad.R2, 230)
        assertEquals(listOf(Pad.L1, Pad.R2), c.sofar)
        assertNull(c.up(Pad.R2, 300))
        assertEquals(Binding.of(Pad.L1, Pad.R2), c.up(Pad.L1, 320))
        c.down(Pad.Start, 1000)
        assertEquals(Binding.hold(Pad.Start), c.up(Pad.Start, 1600))
    }

    // Labels.

    @Test fun bindingsReadInThePromptStyle() {
        val hidden = Binding.of(Pad.L1, Pad.R1, Pad.Select)
        assertEquals("L1+R1+Select", Prompts.bindingText(hidden, "xbox"))
        assertEquals("L1+R1+−", Prompts.bindingText(hidden, "nintendo"))
        // A hold reads "Hold %1$s" from the string resources, which unit tests don't load: the buttons part here.
        assertEquals("+", Prompts.padsText(Binding.hold(Pad.Start), "nintendo"))
        assertEquals("Hold Select", Binding.hold(Pad.Select).label)
    }

    @Test fun hintNamesStandForCommands() {
        assertEquals(Command.Open, Prompts.commandOf("A"))
        assertEquals(Command.Back, Prompts.commandOf("B"))
        assertEquals(Command.Options, Prompts.commandOf("Y"))
        assertEquals(Command.PageDown, Prompts.commandOf("R2"))
        assertEquals(Command.Favourite, Prompts.commandOf("Favourite"))
        assertNull(Prompts.commandOf("L"))
    }
}
