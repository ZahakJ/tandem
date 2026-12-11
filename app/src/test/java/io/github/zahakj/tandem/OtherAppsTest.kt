package io.github.zahakj.tandem

import io.github.zahakj.tandem.PlayerChoices.Does
import io.github.zahakj.tandem.PlayerChoices.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OtherAppsTest {
    private val azahar = LaunchSpec("Azahar", "org.azahar_emu.azahar/org.citra.citra_emu.activities.EmulationActivity", "android.intent.action.VIEW", "data", emptyMap())
    private val retroarch = LaunchSpec("RetroArch · Citra", "${Platforms.RETROARCH}/${Platforms.RETROARCH_ACTIVITY}", null, "extra-path:ROM", emptyMap())
    private val players = listOf(azahar, retroarch)
    private val installed = { pkg: String -> pkg == "com.port.game" }

    @Test fun aChoiceNamesAnAppOnlyWithItsPrefix() {
        assertEquals("com.port.game", OtherApps.packageOf(OtherApps.id("com.port.game")))
        assertNull(OtherApps.packageOf("Azahar"))
        assertNull(OtherApps.packageOf(null))
        assertNull(OtherApps.packageOf("app:"))
    }

    @Test fun theChosenAppJoinsThePlayersLast() {
        val all = OtherApps.with(players, "app:com.port.game", installed)
        assertEquals(listOf("Azahar", "RetroArch · Citra", "app:com.port.game"), all.map { it.name })
        assertEquals("com.port.game", all.last().packageName)
        assertTrue(OtherApps.isOther(all.last()))
    }

    @Test fun anEmulatorsNameARemovedAppOrNothingLeavesThePlayers() {
        assertSame(players, OtherApps.with(players, "Azahar", installed))
        assertSame(players, OtherApps.with(players, null, installed))
        assertSame(players, OtherApps.with(players, "app:com.gone.app", installed))
    }

    @Test fun theSameAppIsNeverListedTwice() {
        val once = OtherApps.with(players, "app:com.port.game", installed)
        assertSame(once, OtherApps.with(once, "app:com.port.game", installed))
    }

    @Test fun thePickerSaysWhatAnOtherAppDoes() {
        val port = OtherApps.spec("com.port.game")
        assertEquals(Source.Other, PlayerChoices.source(port))
        assertEquals(Does.Start, PlayerChoices.does(port, plays = true))
        assertEquals(Does.OwnApp, PlayerChoices.does(port, plays = false))
        // No package manager in a unit test: the package stands in for the app's name.
        assertEquals("com.port.game", PlayerChoices.label(port))
    }

    @Test fun theGamesOwnAppIsItsChoiceInThePicker() {
        val all = OtherApps.with(players, "app:com.port.game", installed)
        val rows = PlayerChoices.options(all, azahar, "app:com.port.game") { false }
        assertEquals(listOf(false, false, true), rows.map { it.chosen })
        assertEquals(listOf(true, false, false), rows.map { it.isDefault })
    }
}
