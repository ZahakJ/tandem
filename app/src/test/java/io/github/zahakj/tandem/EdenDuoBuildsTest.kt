package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Eden Duo comes in two builds (GameScreens.PACKAGES) that Tandem treats as one emulator. */
class EdenDuoBuildsTest {
    private val specs = GameScreens.PACKAGES.map {
        LaunchSpec("Eden Duo", "$it/org.yuzu.yuzu_emu.activities.EmulationActivity", null, "data", emptyMap())
    }
    private val first = GameScreens.PACKAGES[0]
    private val second = GameScreens.PACKAGES[1]

    @Test fun theInstalledBuildIsTheOneListed() {
        assertEquals(listOf(second), PlayerChoices.oneEdenDuo(specs) { it == second }.map { it.packageName })
        assertEquals(listOf(first), PlayerChoices.oneEdenDuo(specs) { true }.map { it.packageName })
        // Neither: the one there is to get.
        assertEquals(listOf(second), PlayerChoices.oneEdenDuo(specs) { false }.map { it.packageName })
        assertNull(GameScreens.installed { false })
    }

    @Test fun bothBuildsHaveAPlayerAndTheirPermission() {
        val platforms = File("src/main/assets/platforms.json").readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()
        for (pkg in GameScreens.PACKAGES) {
            assertTrue(pkg, "\"$pkg/org.yuzu.yuzu_emu.activities.EmulationActivity\"" in platforms)
            assertTrue(pkg, "\"$pkg.permission.CONTROL_COMPANION\"" in manifest)
        }
    }
}
