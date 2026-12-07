package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.Packaging
import io.github.zahakj.tandem.ui.CartKind
import io.github.zahakj.tandem.ui.Device
import io.github.zahakj.tandem.ui.Devices
import io.github.zahakj.tandem.ui.SystemColors
import io.github.zahakj.tandem.ui.SystemMakers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

/** Nintendo Switch 2 as a system of its own, with what each system has: a player, a look, a case. */
class Switch2SystemTest {
    private val switch2: JsonObject by lazy {
        Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject
            .getValue("platforms").jsonArray.map { it.jsonObject }.single { it.getValue("id").jsonPrimitive.content == "switch2" }
    }

    @Test fun playsInBananaNativeByItsFilePath() {
        val player = switch2.getValue("players").jsonArray.map { it.jsonObject }.single()
        assertEquals("dev.bananative.android/dev.bananative.android.Launch", player.getValue("component").jsonPrimitive.content)
        assertEquals("extra-path:game", player.getValue("game").jsonPrimitive.content)
    }

    @Test fun itsArtAlsoGoesBySwitch() {
        // Like the 3DS's ["n3ds", "3ds"]: the scrapers' Switch ids and the art kept under Switch's name reach its games.
        assertEquals(listOf("switch2", "switch"), switch2.getValue("art").jsonArray.map { it.jsonPrimitive.content })
    }

    @Test fun hasItsOwnLookApartFromSwitchs() {
        assertEquals(Device.Hybrid, Devices.of("switch2"))
        assertEquals(CartKind.Switch2Card, CartKind.of("switch2"))
        assertEquals(CartKind.SwitchCard, CartKind.of("switch"))
        assertNotEquals(SystemColors.of("switch"), SystemColors.of("switch2"))
        assertEquals("Nintendo", SystemMakers.of("switch2"))
        assertEquals("switch2", Packaging.of(listOf("switch2", "switch2", "switch"))!!.key)
    }

    @Test fun titleKeysMatchArtNamedByTitle() {
        assertEquals("the legend of kites ocarina of wind", ArtIndex.titleKey("The Legend of Kites: Ocarina of Wind"))
        assertEquals("fire emblem three houses", ArtIndex.titleKey("Fire Emblem: Three Houses"))
    }
}
