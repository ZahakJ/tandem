package io.github.zahakj.tandem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfCompileTest {
    @Test fun compilesAFreshInstallWithItsProfile() {
        assertTrue(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = false))
        assertTrue(SelfCompile.wanted(doneFor = "1200:4", version = "1300:5", compiled = false))
    }

    @Test fun leavesItAloneOtherwise() {
        // Already done for this version, or already compiled (the nightly dexopt, an app store).
        assertFalse(SelfCompile.wanted(doneFor = "1300:5", version = "1300:5", compiled = false))
        assertFalse(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = true))
    }

    @Test fun waitsWhileAGameIsUp() {
        // Skipped, not given up: the next start asks again.
        assertFalse(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = false, gameUp = true))
        assertTrue(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = false, gameUp = false))
    }

    @Test fun stopsAfterAFewFailedTries() {
        assertTrue(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = false, tries = SelfCompile.MAX_TRIES - 1))
        assertFalse(SelfCompile.wanted(doneFor = null, version = "1300:5", compiled = false, tries = SelfCompile.MAX_TRIES))
    }
}
