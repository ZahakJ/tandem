package io.github.zahakj.tandem

import io.github.zahakj.tandem.CocoonPlatforms.sameLaunch
import io.github.zahakj.tandem.PlayerChoices.Does
import io.github.zahakj.tandem.PlayerChoices.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChoicesTest {
    private val eden = LaunchSpec(
        "Eden", "dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity", "android.nfc.action.TECH_DISCOVERED", "data", emptyMap(),
    )
    private val duo = eden.copy(name = "Eden Duo", component = "io.github.zahakj.edenduo/org.yuzu.yuzu_emu.activities.EmulationActivity")
    private val peanuts = LaunchSpec("Peanuts Native", "${PeanutsNative.PKG}/dev.peanuts.launch.LaunchActivity", null, "none", emptyMap())
    private val plus = peanuts.copy(name = "Peanuts Native+", component = "${PeanutsNative.PLUS}/dev.peanuts.launch.LaunchActivity")

    // The two profiles of the owner's Cocoon switch.json, as Cocoon writes them.
    private val cocoonResume = CocoonPlatforms.parseAmStart(
        "Eden (Resume)",
        "-n dev.thorreaper/.ResumeActivity\n  -a android.nfc.action.TECH_DISCOVERED\n  -d {file.uri}\n  --es path {file.path}\n" +
            "  --es target dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity\n",
    )!!
    private val cocoonEden = CocoonPlatforms.parseAmStart(
        "Eden", "-n dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity\n  -a android.nfc.action.TECH_DISCOVERED\n  -d {file.uri}",
    )!!

    @Test fun cocoonsCopyOfABuiltInPlayerIsTheSameLaunch() {
        assertTrue(cocoonEden.sameLaunch(eden))
        assertFalse(cocoonResume.sameLaunch(eden))
        assertFalse(cocoonEden.sameLaunch(duo))
    }

    @Test fun importingCocoonsSwitchFileAddsOnlyTheResumeProfile() {
        val sw = Platform("switch", "Nintendo Switch", "Switch", listOf("switch"), setOf("nsp"), emptySet(), listOf("switch"), listOf(duo, eden, peanuts, plus))
        val imported = CocoonPlatforms.Imported("switch", "Nintendo Switch", "switch", listOf(cocoonResume, cocoonEden), null)
        val merged = CocoonPlatforms.merge(listOf(sw), listOf(imported)).single()
        assertEquals(listOf("Eden Duo", "Eden", "Peanuts Native", "Peanuts Native+", "Eden (Resume)"), merged.allPlayers.map { it.name })
    }

    @Test fun namesLoseTheFrontendAndTheMode() {
        assertEquals("Eden", PlayerChoices.displayName(eden.copy(name = "Eden (Cocoon)")))
        assertEquals("Eden", PlayerChoices.displayName(eden.copy(name = "Eden (cacoon)")))
        assertEquals("Eden", PlayerChoices.displayName(eden.copy(name = "Eden (Daijisho)")))
        assertEquals("Eden", PlayerChoices.displayName(cocoonResume))
        assertEquals("Eden", PlayerChoices.displayName(cocoonResume.copy(name = "Eden (Resume) (Cocoon)")))
        assertEquals("Peanuts Native (custom build)", PlayerChoices.displayName(plus))
        assertEquals("RetroArch · mgba", PlayerChoices.displayName(eden.copy(name = "RetroArch · mgba")))
    }

    @Test fun saysWhatEachProfileDoes() {
        assertEquals(Does.Start, PlayerChoices.does(eden))
        assertEquals(Does.Start, PlayerChoices.does(cocoonEden))
        assertEquals(Does.Resume, PlayerChoices.does(cocoonResume))
        assertEquals(Does.OwnMenu, PlayerChoices.does(eden.copy(game = "none")))
        assertEquals(Does.NeedsPrepare, PlayerChoices.does(peanuts, plays = false))
        assertEquals(Does.Native, PlayerChoices.does(plus, plays = true))
        assertEquals(Does.CocoonOnly, PlayerChoices.does(eden.copy(component = "com.cocoon.frontend/.ShellActivity")))
    }

    @Test fun tagsWhereEachCameFrom() {
        assertEquals(Source.BuiltIn, PlayerChoices.source(eden))
        assertEquals(Source.Cocoon, PlayerChoices.source(cocoonResume))
        assertEquals(Source.Yours, PlayerChoices.source(eden.copy(origin = PlayerChoices.YOURS)))
    }

    @Test fun profilesOfOneAppSitTogether() {
        val rows = PlayerChoices.options(listOf(duo, eden, peanuts, plus, cocoonResume), duo, "Eden (Resume)") { false }
        assertEquals(listOf("Eden Duo", "Eden", "Eden (Resume)", "Peanuts Native", "Peanuts Native+"), rows.map { it.spec.name })
        assertEquals("dev.eden.eden_emulator", rows[2].app)
        assertTrue(rows[0].isDefault)
        assertTrue(rows[2].chosen)
        assertEquals(1, rows.count { it.chosen })
    }

    @Test fun cocoonOnlyProfilesAreLeftOut() {
        val shell = eden.copy(name = "Eden (Cocoon shell)", component = "com.cocoon.frontend/.ShellActivity", origin = CocoonPlatforms.ORIGIN)
        assertEquals(listOf("Eden"), PlayerChoices.options(listOf(eden, shell), eden, null) { false }.map { it.spec.name })
    }

    @Test fun aSwitchGameListsPeanutsBesideTheEmulators() {
        val all = listOf(duo, eden, peanuts, plus)
        assertEquals(all, PlayerChoices.forSwitch(all, switch2 = false, peanutsOnly = false, app = null))
        // Not prepared (or Tandem can't tell): listed, but never the default.
        assertEquals(duo, PlayerChoices.switchDefault(all, false) { false })
        assertEquals(peanuts, PlayerChoices.switchDefault(listOf(peanuts, eden), false) { it == peanuts })
        assertEquals(eden, PlayerChoices.switchDefault(listOf(peanuts, eden), false) { false })
    }

    @Test fun aSwitch2GamePlaysInPeanutsNativePlusAlone() {
        val all = listOf(duo, eden, peanuts, plus)
        assertEquals(listOf(plus), PlayerChoices.forSwitch(all, switch2 = true, peanutsOnly = false, app = null))
        assertEquals(plus, PlayerChoices.switchDefault(listOf(plus), true) { false })
        assertNull(PlayerChoices.switchDefault(emptyList(), true) { true })
    }

    @Test fun aPeanutsPackagePlaysOnlyInPeanutsItsAppFirst() {
        val all = listOf(duo, eden, peanuts, plus)
        assertEquals(listOf(plus, peanuts), PlayerChoices.forSwitch(all, switch2 = false, peanutsOnly = true, app = PeanutsNative.PLUS))
    }

    @Test fun readsTheTitleIdInADumpsName() {
        assertEquals("0100ABCD12340000", NupFiles.idInName("Puddle Patrol [0100abcd12340000][v0].nsp"))
        // An update or an add-on stands for its base game.
        assertEquals("0100ABCD12340000", NupFiles.idInName("Puddle Patrol [0100ABCD12340800][v65536].nsp"))
        assertEquals("0100ABCD12340000", NupFiles.idInName("Puddle Patrol DLC [0100ABCD12341003].nsp"))
        assertTrue(NupFiles.switch2(NupFiles.idInName("Sky Relay [0400AA0011220000].xci")))
        assertNull(NupFiles.idInName("Puddle Patrol.nsp"))
    }
}
