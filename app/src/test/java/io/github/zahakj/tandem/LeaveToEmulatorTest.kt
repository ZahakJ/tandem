package io.github.zahakj.tandem

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Leave to emulator gives the bottom screen to the emulator (CompanionMode.leavesScreenToEmulator). */
class LeaveToEmulatorTest {
    @Test fun onlyLeaveToEmulatorLeavesTheScreenToTheEmulator() {
        assertTrue(CompanionMode.leavesScreenToEmulator(GameCompanion.OFF))
        for (mode in listOf(GameCompanion.ART, GameCompanion.TANDEM, GameCompanion.DARK)) {
            assertFalse(mode, CompanionMode.leavesScreenToEmulator(mode))
        }
    }

    @Test fun theOnlyPlayerAskedToHideItsScreenIsTheOneTandemStopsAskingThere() {
        val platforms = Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject.getValue("platforms").jsonArray
        val asking = platforms.flatMap { p ->
            ((p.jsonObject["players"] as? JsonArray).orEmpty()).map { it.jsonObject }
        }.filter { (it["extras"] as? JsonObject)?.containsKey(GameScreens.EXTRA_COMPANION) == true }
            .map { it.getValue("name").jsonPrimitive.content }.distinct()
        assertEquals(listOf("Eden Duo"), asking)
    }
}
