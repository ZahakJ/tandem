package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorPrefsTest {
    @Test fun anOldMiniNeverTurnsTheFrameRateOn() {
        assertFalse(MonitorPrefs.decode("""{"mini":true}""").fpsPill)
        assertFalse(MonitorPrefs.decode("""{"mini":true,"graph":false}""").fpsPill)
        // The rest of an old file still reads.
        assertFalse(MonitorPrefs.decode("""{"mini":true,"graph":false}""").graph)
    }

    @Test fun theFrameRateIsOffUntilTurnedOn() {
        assertFalse(MonitorSettings().fpsPill)
        assertFalse(MonitorPrefs.decode("{}").fpsPill)
        assertFalse(MonitorPrefs.decode("not json").fpsPill)
        assertTrue(MonitorPrefs.decode("""{"fpsPill":true}""").fpsPill)
        assertTrue(MonitorPrefs.decode("""{"mini":false,"fpsPill":true}""").fpsPill)
    }

    @Test fun middleStaysAsSaved() {
        assertEquals(MiddleMode.Ayn, MonitorPrefs.decode("""{"middle":"${MiddleMode.Ayn.id}","mini":true}""").middleMode)
    }

    @Test fun theMiddleButtonOpensTheCompanionUnlessToldOtherwise() {
        assertFalse(MonitorSettings().opensMonitor)
        // A file from before the choice existed: the companion.
        assertFalse(MonitorPrefs.decode("""{"middle":"monitor"}""").opensMonitor)
        assertTrue(MonitorPrefs.decode("""{"opens":"monitor"}""").opensMonitor)
        assertFalse(MonitorPrefs.decode(MonitorPrefs.encode(MonitorSettings())).opensMonitor)
        assertTrue(MonitorPrefs.decode(MonitorPrefs.encode(MonitorSettings(opens = MonitorSettings.OPENS_MONITOR))).opensMonitor)
    }
}
