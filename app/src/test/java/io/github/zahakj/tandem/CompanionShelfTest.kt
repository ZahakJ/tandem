package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompanionShelfTest {
    @Test fun startsWithTheBrowserAndDiscordWhenInstalled() {
        assertEquals(listOf("org.ironfoxoss.ironfox", CompanionShelf.DISCORD), CompanionShelf.defaults("org.ironfoxoss.ironfox") { true })
        assertEquals(listOf("org.ironfoxoss.ironfox"), CompanionShelf.defaults("org.ironfoxoss.ironfox") { false })
        assertEquals(listOf(CompanionShelf.DISCORD), CompanionShelf.defaults(null) { it == CompanionShelf.DISCORD })
        // Android's own chooser is not a browser.
        assertEquals(emptyList<String>(), CompanionShelf.defaults("android") { false })
    }

    @Test fun togglingAddsAtTheEndTakesOffAndStopsWhenFull() {
        assertEquals(listOf("a", "b"), CompanionShelf.toggle(listOf("a"), "b"))
        assertEquals(listOf("b"), CompanionShelf.toggle(listOf("a", "b"), "a"))
        val full = List(CompanionShelf.MAX) { "app$it" }
        assertNull(CompanionShelf.toggle(full, "more"))
        // Taking one off a full row still works.
        assertEquals(full - "app0", CompanionShelf.toggle(full, "app0"))
    }
}
