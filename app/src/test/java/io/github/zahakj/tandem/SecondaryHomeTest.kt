package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tandem's bottom-screen Home (SecondaryHome.kt): what it shows, and which stock launcher it opens on purpose. */
class SecondaryHomeTest {
    private val own = "io.github.zahakj.tandem"

    @Test fun anAppInFrontIsShownByName() {
        assertEquals(SecondaryHome.Front.App("com.droiddeck.launcher"), SecondaryHome.classify("com.droiddeck.launcher", own, game = false))
    }

    @Test fun gamesNeverShowTheirName() {
        assertEquals(SecondaryHome.Front.Game("org.ppsspp.ppsspp"), SecondaryHome.classify("org.ppsspp.ppsspp", own, game = true))
    }

    @Test fun tandemItselfOrNothingIsTheGreeting() {
        assertNull(SecondaryHome.classify(own, own, game = false))
        assertNull(SecondaryHome.classify(null, own, game = false))
        assertNull(SecondaryHome.classify("com.android.systemui", own, game = false))
    }

    @Test fun picksLauncher3OverOtherHomes() {
        val homes = listOf(
            "com.android.settings" to "com.android.settings.FallbackHome",
            own to "$own.MainActivity",
            "com.other.home" to "com.other.home.Main",
            "com.android.launcher3" to "com.android.launcher3.uioverrides.QuickstepLauncher",
        )
        val c = SecondaryHome.pickStock(homes, own)
        assertEquals("com.android.launcher3" to "com.android.launcher3.uioverrides.QuickstepLauncher", c)
    }

    @Test fun neverPicksTandemOrFallbackHome() {
        assertNull(SecondaryHome.pickStock(listOf(own to "$own.SecondaryHomeActivity", "com.android.settings" to "x.FallbackHome", "android" to "x.ResolverActivity"), own))
        assertEquals("com.other.home", SecondaryHome.pickStock(listOf(own to "a", "com.other.home" to "b"), own)?.first)
    }

    @Test fun androidStartingItAgainInAFreshProcessCameUpOnItsOwn() {
        assertTrue(SecondaryHome.cameUpOnItsOwn(restored = false, homeIntent = true, quiet = false, processAgeMs = 400))
        assertTrue(SecondaryHome.cameUpOnItsOwn(restored = false, homeIntent = false, quiet = true, processAgeMs = 3_600_000))
    }

    @Test fun aHomeInALongRunningProcessOrARestoredOneIsNot() {
        assertFalse(SecondaryHome.cameUpOnItsOwn(restored = false, homeIntent = true, quiet = false, processAgeMs = 60_000))
        assertFalse(SecondaryHome.cameUpOnItsOwn(restored = false, homeIntent = false, quiet = false, processAgeMs = 400))
        assertFalse(SecondaryHome.cameUpOnItsOwn(restored = true, homeIntent = true, quiet = true, processAgeMs = 400))
    }

    /** `dumpsys activity activities | grep -E 'Display #|ResumedActivity'` on the Thor right after Tandem restarted under OoT. */
    private val restarted = """
        Display #0 (activities from top to bottom):
            topResumedActivity=ActivityRecord{2344a1d u0 dev.nxnative.android.peanuts.plus/dev.nxnative.android.GameActivity t10138}
            ResumedActivity: ActivityRecord{2344a1d u0 dev.nxnative.android.peanuts.plus/dev.nxnative.android.GameActivity t10138}
        Display #2 (activities from top to bottom):
            ResumedActivity: ActivityRecord{a5441d4 u0 io.github.zahakj.tandem/.SecondaryHomeActivity t10140}
    """.trimIndent()

    @Test fun handsTheTopBackToTheGameOnTheTopScreen() {
        assertEquals(10138, SecondaryHome.handBackTask(restarted, own))
    }

    @Test fun neverToTandemOrTheSystemOrWithoutATask() {
        assertNull(SecondaryHome.handBackTask(restarted.replace("dev.nxnative.android.peanuts.plus/dev.nxnative.android.GameActivity", "$own/.MainActivity"), own))
        assertNull(SecondaryHome.handBackTask(restarted.replace("dev.nxnative.android.peanuts.plus/", "com.android.systemui/"), own))
        assertNull(SecondaryHome.handBackTask(restarted.replace(" t10138}", "}"), own))
        assertNull(SecondaryHome.handBackTask(null, own))
        assertNull(SecondaryHome.handBackTask("Display #0 (activities from top to bottom):", own))
    }
}
