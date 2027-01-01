package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppShelvesTest {
    private fun app(n: String, use: AppUse = AppUse.Other, system: Boolean = false, emulator: Boolean = false, opened: Long = 0) = ShelfApp("p.$n", n, use, system, emulator, opened)
    private fun shown(s: List<AppShelf>) = s.map { it.kind to it.apps.map { a -> a.label } }

    @Test fun pinnedKeepTheirOrderAndEveryAppStandsOnce() {
        val apps = listOf(
            app("Zed", opened = 5), app("Ant", opened = 9), app("Reel", AppUse.Media, opened = 7), app("Tunes", AppUse.Media), app("Cast", AppUse.Media), app("Radio", AppUse.Media),
            app("Files", system = true), app("Twofold", emulator = true), app("book"),
        )
        val s = AppShelves.of(apps, listOf("p.Zed", "p.Ant", "p.gone", "p.Zed"), emptySet())
        assertEquals(
            listOf(
                ShelfKind.Pinned to listOf("Zed", "Ant"), ShelfKind.Lately to listOf("Reel"), ShelfKind.Media to listOf("Cast", "Radio", "Tunes"),
                ShelfKind.More to listOf("book"), ShelfKind.Emulators to listOf("Twofold"), ShelfKind.System to listOf("Files"),
            ),
            shown(s),
        )
        assertEquals(apps.size, s.sumOf { it.apps.size })
    }

    @Test fun aShelfOfTwoJoinsTheRest() {
        val rest = (1..7).map { app("x$it") }
        val s = AppShelves.of(rest + listOf(app("b", AppUse.Media), app("c", AppUse.Web)), emptyList(), emptySet())
        assertEquals(listOf(ShelfKind.More to listOf("b", "c") + rest.map { it.label }), shown(s))
    }

    @Test fun aFewAppsAreOneShelfThePinnedFirstTheToolsLast() {
        val s = AppShelves.of(listOf(app("Files", system = true), app("b", opened = 9), app("a", AppUse.Media), app("Zed")), listOf("p.Zed"), emptySet())
        assertEquals(listOf(ShelfKind.All to listOf("Zed", "a", "b", "Files")), shown(s))
        assertEquals(emptyList<AppShelf>(), AppShelves.of(emptyList(), emptyList(), emptySet()))
    }

    @Test fun hiddenStaysHiddenEvenPinnedLatelyOrSearched() {
        val apps = listOf(app("one", opened = 3)) + (1..9).map { app("x$it") }
        assertEquals(listOf(ShelfKind.More to (1..9).map { "x$it" }), shown(AppShelves.of(apps, listOf("p.one"), setOf("p.one"))))
        assertEquals(emptyList<ShelfApp>(), AppShelves.search(apps, "one", setOf("p.one")))
    }

    @Test fun latelyIsOneRowNewestFirst() {
        val s = AppShelves.of((1..9).map { app("a$it", opened = it.toLong()) }, emptyList(), emptySet())
        assertEquals(listOf(ShelfKind.Lately to listOf("a9", "a8", "a7", "a6"), ShelfKind.More to listOf("a1", "a2", "a3", "a4", "a5")), shown(s))
    }

    @Test fun latelyFillsTheRowThereIs() {
        val s = AppShelves.of((1..12).map { app("a$it", opened = it.toLong()) }, emptyList(), emptySet(), row = 7)
        assertEquals(7, s.first { it.kind == ShelfKind.Lately }.apps.size)
    }

    @Test fun searchPutsNamesThatBeginWithItFirst() {
        val apps = listOf(app("Big Tunes"), app("Tunes"), app("Atlas"))
        assertEquals(listOf("Tunes", "Big Tunes"), AppShelves.search(apps, " tun", emptySet()).map { it.label })
        assertEquals(emptyList<ShelfApp>(), AppShelves.search(apps, " ", emptySet()))
    }

    @Test fun onlyTheNewestAreRemembered() {
        val all = (1..60).fold(emptyMap<String, Long>()) { m, i -> AppsOpened.with(m, "p$i", i.toLong()) }
        assertEquals(AppsOpened.KEPT, all.size)
        assertEquals("p60", all.keys.first())
        assertEquals(100L, AppsOpened.with(all, "p30", 100)["p30"])
        assertEquals(emptyMap<String, Long>(), AppsOpened.decode("not json"))
    }
}
