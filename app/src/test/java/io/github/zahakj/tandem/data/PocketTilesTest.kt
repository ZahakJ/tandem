package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What "Pocket" does to the tiles: a home arranged by hand keeps every place, and a size the player gave stays. */
class PocketTilesTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun shown(slots: List<String>, lanes: Int = 3) = GridShown(slots, slots.filter { it.isNotEmpty() }.toSet(), lanes)
    private fun parts(played: String? = "game:a", tall: List<String> = emptyList(), free: List<String> = emptyList()) = PocketTiles.Parts(played, tall, free)

    @Test fun aHomeNeverArrangedGetsTheLastPlayedFirst() {
        val out = PocketTiles.dress(IconGridConfig(), shown(listOf("s:a", "s:b", "s:c")), parts())
        assertEquals(listOf("game:a"), out.order)
        assertEquals(mapOf("game:a" to GridSpan(2, 1)), out.spans)
    }

    @Test fun aHomeOfSystemsGetsGamesFirst() {
        val g = List(9) { "game:$it" }
        val out = PocketTiles.dress(IconGridConfig(), shown(listOf("s:a", "s:b")), PocketTiles.Parts("game:p", g, listOf("game:8"), g, "folder:f"))
        assertEquals(listOf("game:p", "game:0", "game:1", "", "game:2", "", "folder:f", "game:8", "game:3", "game:4", "game:5", "game:6", "", "game:7"), out.order)
        assertEquals(PocketTiles.TALL, out.spans["game:2"])
    }

    @Test fun aHomeArrangedByHandStandsBehindTheGamesAsItWas() {
        val hand = listOf("s:a", "", "s:b", "s:c")
        val g = listOf("game:0", "game:1")
        val out = PocketTiles.dress(IconGridConfig(order = hand, lanes = 3), shown(hand), PocketTiles.Parts("game:p", g, emptyList(), g))
        assertEquals(listOf("game:p", "game:0", "game:1", "", "", "") + hand, out.order)
    }

    @Test fun theLastPlayedGameGrowsOnlyOverEmptyPlaces() {
        val free = listOf("game:a", "s:b", "s:c", "", "s:d")
        val c = IconGridConfig(order = free, lanes = 3, added = listOf("game:a"))
        val out = PocketTiles.dress(c, shown(free), parts())
        assertEquals(GridSpan(2, 1), out.spans["game:a"])
        assertEquals("no tile moves", free, out.order)
    }

    @Test fun aFullHomeStaysAsItIs() {
        val full = List(15) { if (it == 0) "game:a" else "s:$it" }
        val c = IconGridConfig(order = full, lanes = 3)
        assertEquals(c, PocketTiles.dress(c, shown(full), parts(tall = listOf("game:a"))).copy(dressed = null))
    }

    @Test fun aSizeOrShapeThePlayerGaveStays() {
        val slots = listOf("game:a", "", "", "", "game:b", "")
        val c = IconGridConfig(order = slots, lanes = 3, spans = mapOf("game:a" to GridSpan(1, 2)), styles = mapOf("game:b" to FolderStyle(shape = FolderStyle.SHAPE_CIRCLE)))
        val out = PocketTiles.dress(c, shown(slots), parts(tall = listOf("game:a", "game:b"), free = listOf("game:b")))
        assertEquals(c.spans, out.spans)
        assertEquals(c.styles, out.styles)
    }

    @Test fun oneGameIsTallAndAnotherCutOut() {
        val slots = listOf("game:b", "", "game:c")
        val out = PocketTiles.dress(IconGridConfig(order = slots, lanes = 3), shown(slots), parts(played = null, tall = listOf("game:b", "game:c"), free = listOf("game:b", "game:c")))
        assertEquals(mapOf("game:b" to GridSpan(1, 2)), out.spans)
        assertEquals(FolderStyle.SHAPE_FREE, out.styles["game:c"]?.shape)
        assertFalse("game:b" in out.styles)
    }

    private val hand = listOf("game:a", "s:b", "s:c", "", "game:b", "s:d")
    private fun on(c: IconGridConfig = IconGridConfig(order = hand, lanes = 3, added = listOf("game:a", "game:b"))) = c to PocketTiles.dress(c, shown(c.order), parts())

    @Test fun anotherGamePlayedTakesTheWideTileAndNoGameIsThereTwice() {
        val (c, out) = on()
        val next = PocketTiles.follow(out, "game:b")
        assertEquals(listOf("game:b", "s:b", "s:c", "", "game:a", "s:d"), next.order)
        assertEquals(mapOf("game:b" to PocketTiles.WIDE), next.spans)
        assertEquals("a game away from the home is its guest", listOf("game:z", "s:b", "s:c", "", "game:b", "s:d"), PocketTiles.follow(next, "game:z").order)
        assertEquals("and all of it goes back", c, PocketTiles.undress(next))
        assertEquals(c, PocketTiles.undress(PocketTiles.follow(next, "game:z")))
    }

    // Each on a place of its own, with gaps the player left.
    private val own = listOf("game:a", "s:b", "s:c", "", "game:b", "s:d", "game:c", "game:d", "s:e", "", "game:e")
    private val owned = IconGridConfig(order = own, lanes = 3, added = listOf("a", "b", "c", "d", "e").map { "game:$it" }, version = GridTree.SHORTCUTS)

    @Test(timeout = 60_000) fun playingWritesNothingIntoThePlayersOrder() {
        val dir = tmp.root
        fun disk(): IconGridConfig { IconGridStore.flush(); return GridJson.json.decodeFromString(IconGridConfig.serializer(), java.io.File(dir, "icon-grid.json").readText()) }
        fun again() { IconGridStore.flush(); val was = IconGridStore.config; IconGridStore.useDir(dir); assertEquals("a start shows it as it was", was, IconGridStore.config) }
        fun play(g: String, mine: List<String>) {
            IconGridStore.update { PocketTiles.follow(it, g) }
            val c = IconGridStore.config
            assertEquals("in front", g, c.order[0]); assertEquals(PocketTiles.WIDE, c.spans[g])
            assertEquals("none twice, none lost", (mine.filter { it.isNotEmpty() } + g).toSet().sorted(), c.order.filter { it.isNotEmpty() }.sorted())
            assertEquals("$g: the whole order on disk", mine, disk().order); assertEquals(owned.added, disk().added); assertEquals(mapOf("game:a" to PocketTiles.WIDE), disk().spans)
        }
        try {
            IconGridStore.useDir(dir)
            IconGridStore.update { PocketTiles.dress(owned, shown(own), parts()) }
            play("game:b", own); play("game:c", own); again()
            play("game:z", own); again()
            assertEquals("the tile it stands for is beside it", 9, IconGridStore.config.order.indexOf("game:a"))
            // The player changes the places of two, as the grid does it: from what is on the screen.
            val c = IconGridStore.config
            IconGridStore.setSlots(GridSlots.swapInto(c.order, 3, c.spans.mapValues { GridSlots.extent(it.value, false) }, "s:d", c.order.indexOf("s:e"))!!, 3)
            val mine = own.map { when (it) { "s:d" -> "s:e"; "s:e" -> "s:d"; else -> it } }
            assertEquals(mine, disk().order)
            play("game:d", mine); again(); play("game:e", mine)
            IconGridStore.update(PocketTiles::undress)
            assertEquals("Pocket off", owned.copy(order = mine), IconGridStore.config); assertEquals(owned.copy(order = mine), disk())
        } finally { IconGridStore.useDir(null) }
    }

    @Test fun aGameOfAnotherSizeGetsItBack() {
        val c = owned.copy(order = listOf("game:a", "s:b", "s:c", "", "", "", "game:b", "", "s:d"), added = listOf("game:a", "game:b"), spans = mapOf("game:b" to PocketTiles.TALL))
        val out = PocketTiles.dress(c, shown(c.order), parts())
        val next = PocketTiles.follow(out, "game:b")
        assertEquals(mapOf("game:b" to PocketTiles.WIDE, "game:a" to PocketTiles.TALL), next.spans)
        assertEquals(out, PocketTiles.rest(next))
        assertEquals(c, PocketTiles.undress(next))
    }

    @Test fun aGuestPutOnWithPocketLeavesTheNextGamesOwnPlaceEmpty() {
        val c = owned.copy(order = listOf("", "s:a", "s:b", "", "game:b", "s:c"), added = listOf("game:b"))
        val out = PocketTiles.dress(c, shown(c.order), parts("game:z"))
        val next = PocketTiles.follow(out, "game:b")
        assertEquals("only what is on the home", listOf("game:b"), next.added)
        assertEquals(out, PocketTiles.rest(next)); assertEquals(c, PocketTiles.undress(next))
    }

    @Test fun aTileTakenOffOrSizedWhileAnotherIsInFrontStaysSo() {
        val out = PocketTiles.dress(owned, shown(own), parts())
        val next = PocketTiles.follow(out, "game:c")
        val off = GridTree.offHome(next, "game:c")
        assertEquals(off.order, PocketTiles.undress(off).order)
        val without = GridTree.offHome(next, "game:a")
        val later = PocketTiles.follow(without, "game:d")
        assertFalse("game:a" in later.order || "game:a" in PocketTiles.undress(later).order)
        assertEquals("the one left has the place", "game:c", PocketTiles.rest(later).order[0])
        assertEquals(emptyMap<String, GridSpan>(), PocketTiles.undress(later).spans)
    }

    @Test fun theColumnsOfTheGamesGoThoughATileWasMoved() {
        val hand = listOf("s:a", "", "s:b", "s:c")
        val g = listOf("game:0", "game:1")
        val out = PocketTiles.dress(IconGridConfig(order = hand, lanes = 3), shown(hand), PocketTiles.Parts("game:p", g, emptyList(), g))
        val played = PocketTiles.follow(out, "game:1")
        val moved = played.copy(order = GridSlots.swapInto(played.order, 3, emptyMap(), "s:c", 7)!!)
        assertEquals(listOf("s:a", "s:c", "s:b"), PocketTiles.undress(moved).order)
    }

    @Test fun aGuestGoesWhenAnotherIsPlayed() {
        val c = IconGridConfig(order = listOf("", "s:a", "s:b", "", "s:c"), lanes = 3)
        val out = PocketTiles.dress(c, shown(c.order), parts("game:z"))
        assertEquals("game:z", out.order[0])
        val next = PocketTiles.follow(out, "game:y")
        assertEquals(listOf("game:y"), next.added)
        assertEquals("game:y", next.order[0])
        assertEquals(c, PocketTiles.undress(next))
    }

    @Test fun putOnTwiceItChangesNothing() { val (_, out) = on(); assertSame(out, PocketTiles.dress(out, shown(out.order), parts("game:b"))) }

    @Test fun whatThePlayerChangedSinceStaysWhenItGoes() {
        val (_, out) = on()
        val mine = out.copy(order = listOf("s:b", "game:a", "s:c", "", "game:b", "s:d", "game:n"), added = out.added + "game:n", spans = out.spans + ("game:b" to PocketTiles.TALL))
        val off = PocketTiles.undress(mine)
        assertEquals(mine.order, off.order)
        assertEquals(mapOf("game:b" to PocketTiles.TALL), off.spans)
        assertEquals(listOf("game:a", "game:b", "game:n"), off.added)
    }

    @Test fun aTileMadeAnotherSizeIsThePlayersOwn() {
        val (_, out) = on()
        val mine = out.copy(spans = out.spans + ("game:a" to GridSpan(2, 2)))
        val next = PocketTiles.follow(mine, "game:b")
        assertEquals(mine.order, next.order)
        assertEquals(null, next.dressed?.lead)
    }
}
