package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** How the battery shows: settings from before there was a choice keep what they had, and older versions read the new ones. */
class BatteryShowTest {
    private fun read(json: String) = Store.json.decodeFromString<Settings>(json).look

    @Test fun olderSettingsKeepWhatTheyHad() {
        assertEquals(BatteryShow.PERCENT, read("""{}""").batteryShow)
        assertEquals(BatteryShow.PERCENT, read("""{"look":{"battery":true,"clock":"24"}}""").batteryShow)
        assertEquals(BatteryShow.OFF, read("""{"look":{"battery":false}}""").batteryShow)
        assertEquals("24", read("""{"look":{"battery":true,"clock":"24"}}""").clock)
    }

    @Test fun everyChoiceIsKept() {
        for (how in BatteryShow.ids) {
            val saved = Store.json.encodeToString(Settings.serializer(), Settings(look = Look().withBattery(how)))
            assertEquals(how, read(saved).batteryShow)
            // All an older version knows: on or off.
            assertEquals(how != BatteryShow.OFF, read(saved).battery)
        }
    }

    @Test fun anUnknownChoiceFallsBack() {
        assertEquals(BatteryShow.PERCENT, read("""{"look":{"batteryStyle":"ring"}}""").batteryShow)
        assertEquals(BatteryShow.OFF, read("""{"look":{"batteryStyle":"ring","battery":false}}""").batteryShow)
    }
}
