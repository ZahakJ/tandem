package io.github.zahakj.tandem.monitor

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameFeedTest {
    @After fun tidy() = GameFeed.clear()

    @Test fun aPushIsFreshForAFewSeconds() {
        GameFeed.put("dev.nxnative.android.peanuts.plus", """{"schema":2,"written":1}""", at = 10_000)
        assertEquals("dev.nxnative.android.peanuts.plus", GameFeed.fresh(now = 12_000)?.pkg)
        assertEquals("dev.nxnative.android.peanuts.plus", GameFeed.fresh(now = 10_000 + GameFeed.FRESH_MS)?.pkg)
        // The game paused or closed: nothing is passed off as now.
        assertNull(GameFeed.fresh(now = 10_001 + GameFeed.FRESH_MS))
        // A clock that went back (another boot): not this push.
        assertNull(GameFeed.fresh(now = 9_000))
    }

    @Test fun nothingEmptyOrHuge() {
        GameFeed.put("a.game", "", at = 1)
        assertNull(GameFeed.fresh(now = 2))
        GameFeed.put("a.game", "x".repeat(GameFeed.MAX_CHARS + 1), at = 1)
        assertNull(GameFeed.fresh(now = 2))
    }

    @Test fun theNewestPushWins() {
        GameFeed.put("one.game", "{}", at = 1)
        GameFeed.put("two.game", "{\"x\":1}", at = 2)
        assertEquals("two.game", GameFeed.fresh(now = 3)?.pkg)
        assertEquals("{\"x\":1}", GameFeed.fresh(now = 3)?.text)
    }
}
