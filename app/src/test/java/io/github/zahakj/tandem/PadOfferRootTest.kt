package io.github.zahakj.tandem

import io.github.zahakj.tandem.monitor.RootShell
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A pad plugged in during a game is only offered: what Tandem looks up for that never brings the root app's question. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class PadOfferRootTest {
    private val there = RootShell.there
    private val ask = RootShell.ask
    private var asked = 0

    @Before fun rooted() { RootShell.there = { true }; RootShell.ask = { asked++; false }; RootShell.askAgain(null as File?) }
    @After fun back() { RootShell.there = there; RootShell.ask = ask; RootShell.askAgain(null as File?) }

    @Test fun anOfferNeverAsks() {
        for (cmd in listOf(arrayOf("dumpsys", "input"), arrayOf("cat", "/system/usr/keylayout/Generic.kl"))) assertEquals(null, PadLink.command(false, *cmd))
        assertEquals("an offer asked for root", 0, asked)
        assertFalse(RootShell.wasRefused())
    }
}
