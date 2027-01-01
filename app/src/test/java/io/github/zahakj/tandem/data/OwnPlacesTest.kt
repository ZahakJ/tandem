package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Each of Tandem's own apps stands in one place, and only a player puts one in two. */
class OwnPlacesTest {
    private val fresh = OwnPlaces.State(dock = listOf("tandem:handbook"))
    private fun where(s: OwnPlaces.State, spots: Boolean = true) = OwnPlaces.ALL.associateWith { OwnPlaces.places(s, it, spots) }

    @Test fun nothingStandsTwiceToBeginWith() {
        for (shop in listOf(false, true)) for (dockOn in listOf(false, true)) for (barOn in listOf(false, true)) for (spots in listOf(false, true)) {
            val s = fresh.copy(shop = shop, dockOn = dockOn, barOn = barOn)
            for ((id, p) in where(s, spots)) assertEquals("$id shop=$shop dock=$dockOn bar=$barOn spots=$spots", 1, p.size)
        }
        val s = where(fresh.copy(shop = true))
        assertEquals(setOf(OwnPlace.Home), s["upnext"]); assertEquals(setOf(OwnPlace.Home), s["shop"])
        assertEquals(setOf(OwnPlace.Bar), s["settings"]); assertEquals(setOf(OwnPlace.Dock), s["handbook"])
        for (id in listOf("themes", "files", "notes", "pad", "system")) assertEquals(id, setOf(OwnPlace.Start), s[id])
    }

    @Test fun movedAnywhereItIsThereAndNowhereElse() {
        for (id in OwnPlaces.ALL) for (from in OwnPlace.entries) for (to in OwnPlace.entries) {
            val room = fresh.copy(shop = true, icons = listOf("plaza"))
            val s = OwnPlaces.move(OwnPlaces.move(room, id, from), id, to)
            assertEquals("$id $from $to", setOf(to), OwnPlaces.places(s, id))
            for (other in OwnPlaces.ALL - id) assertEquals("$other, moving $id", OwnPlaces.places(room, other), OwnPlaces.places(s, other))
        }
    }

    @Test fun theDockWinsOverTheBarOnlyWhereItShows() {
        val s = fresh.copy(dock = listOf("tandem:settings"))
        assertFalse("settings" in OwnPlaces.bar(s))
        assertTrue("settings" in OwnPlaces.bar(s.copy(dockOn = false)))
    }

    @Test fun aListOfGamesHasTheHomesAppsInItsBar() = assertTrue("upnext" in OwnPlaces.bar(fresh, spots = false))

    @Test fun alongTheBarAndTheHome() {
        assertEquals(listOf("achievements", "plaza"), OwnPlaces.bar(OwnPlaces.along(fresh, "plaza", 1)).take(2))
        assertEquals(fresh, OwnPlaces.along(fresh, "plaza", -1))
        val s = fresh.copy(shop = true, order = listOf("tandem:upnext", "s:gba", "tandem:shop"))
        assertEquals(listOf("tandem:shop", "s:gba", "tandem:upnext"), OwnPlaces.alongHome(s, "upnext", 1).order)
    }

    /** The home the import left: the tiles in its record go, the rest closes up, what a player put there stays. */
    @Test fun theImportsTwinsGoOnce() {
        val four = listOf("tandem:themes", "tandem:journal", "tandem:gallery", "tandem:settings")
        val c = IconGridConfig(order = four + listOf("s:gba", "", "app:tandem:achievements"), added = four + "app:tandem:achievements")
        val now = OwnPlaces.tidy(c, fresh.copy(added = c.added, order = c.order), four.toSet())
        assertEquals(listOf("s:gba", "", "app:tandem:achievements"), now.order)
        assertEquals(listOf("app:tandem:achievements"), now.added)
        // Put back by hand afterwards, one stays; and with 0.17.1's tidy done, so does what was put there since.
        val back = now.copy(added = now.added + "tandem:journal")
        assertEquals(back, OwnPlaces.tidy(back, fresh, four.toSet()))
        assertTrue("tandem:journal" in OwnPlaces.tidy(c.copy(own = 1), fresh, four.toSet()).added)
    }

    @Test fun anImportsTileInAFolderStaysInIt() {
        val two = listOf("tandem:journal", "tandem:gallery")
        val c = IconGridConfig(order = listOf("folder:1", "tandem:journal"), added = two, folders = listOf(HomeFolder(id = "folder:1", name = "Mine", items = listOf("tandem:gallery"))))
        val now = OwnPlaces.tidy(c, fresh, two.toSet())
        assertEquals(listOf("tandem:gallery"), now.added)
        assertEquals(c.folders, now.folders)
    }

    @Test fun anImportsTileStaysWhenItsIconWasTakenOffTheBar() {
        val two = listOf("tandem:journal", "tandem:gallery")
        val c = IconGridConfig(order = two, added = two)
        assertEquals(listOf("tandem:gallery"), OwnPlaces.tidy(c, fresh.copy(barHidden = listOf("gallery")), two.toSet()).added)
        // In the dock it has its place already.
        assertEquals(emptyList<String>(), OwnPlaces.tidy(c, fresh.copy(barHidden = listOf("gallery"), dock = two), two.toSet()).added)
    }

    @Test fun anAppTheListDoesNotKnowIsOnTheHomeOnceAddedByHand() {
        assertTrue("brandnew" in OwnPlaces.home(fresh.copy(added = listOf("tandem:brandnew"))))
        assertFalse("brandnew" in OwnPlaces.home(fresh))
    }

    @Test fun aHomeWithoutTheBarKeepsItsTiles() {
        val s = fresh.copy(barOn = false)
        val now = OwnPlaces.tidy(IconGridConfig(hidden = listOf("tandem:files")), s, emptySet())
        val home = OwnPlaces.home(s.copy(added = now.added, hidden = now.hidden))
        assertTrue(home.containsAll(listOf("plaza", "achievements", "journal", "gallery", "upnext", "notes", "themes", "pad")))
        assertFalse("files" in home)
    }

    @Test fun whatWasPutAwayInTheBarIsNotATileNow() {
        val s = fresh.copy(barHidden = listOf("upnext", "gallery"))
        val now = OwnPlaces.tidy(IconGridConfig(), s, emptySet())
        assertEquals(setOf(OwnPlace.Start), OwnPlaces.places(s.copy(hidden = now.hidden), "upnext"))
        assertEquals(setOf(OwnPlace.Start), OwnPlaces.places(s.copy(hidden = now.hidden), "gallery"))
    }

    /** Stats is in the Journal: wherever it was kept, the Journal is, once, and nothing else has moved. */
    @Test fun whereStatsStoodTheJournalIs() {
        fun now(s: OwnPlaces.State, first: Boolean = true) = OwnIds.state(s, first)
        assertEquals(listOf("plaza", "journal", "gallery"), now(fresh.copy(icons = listOf("plaza", "stats", "gallery"))).icons)
        assertEquals("the Journal's own place wins", listOf("plaza", "gallery", "journal"), now(fresh.copy(icons = listOf("plaza", "stats", "gallery", "journal"))).icons)
        // Off the bar was only the Journal: Stats was there, so the Journal is; with both off, it is off.
        assertTrue("journal" in OwnPlaces.bar(now(fresh.copy(barHidden = listOf("journal")))))
        assertFalse("journal" in OwnPlaces.bar(now(fresh.copy(barHidden = listOf("journal", "stats")))))
        assertEquals("on the home by hand, it stays there alone", setOf(OwnPlace.Home), OwnPlaces.places(now(fresh.copy(icons = listOf("stats"), added = listOf("tandem:journal"))), "journal"))
        // On the home and in the dock, each way a tile is kept, the others in their slots.
        val home = now(fresh.copy(icons = emptyList(), added = listOf("tandem:stats", "app:tandem:files"), order = listOf("s:gba", "tandem:stats", "", "app:tandem:files")))
        assertEquals(listOf("tandem:journal", "app:tandem:files") to listOf("s:gba", "tandem:journal", "", "app:tandem:files"), home.added to home.order)
        val both = now(fresh.copy(icons = emptyList(), added = listOf("app:tandem:stats", "tandem:journal"), order = listOf("app:tandem:stats", "s:gba", "tandem:journal")))
        assertEquals(listOf("tandem:journal") to listOf("", "s:gba", "tandem:journal"), both.added to both.order)
        assertEquals(setOf(OwnPlace.Dock), OwnPlaces.places(now(fresh.copy(dock = listOf("app.game", "tandem:stats"))), "journal"))
        assertEquals("the tile's design goes with it", mapOf("tandem:journal" to 1, "s:gba" to 2), OwnIds.styles(mapOf("tandem:stats" to 1, "s:gba" to 2)))
        assertEquals(mapOf("tandem:journal" to 3), OwnIds.styles(mapOf("tandem:stats" to 1, "tandem:journal" to 3)))
        assertEquals(listOf("s:gba", "tandem:journal", "s:nds"), OwnIds.folders(listOf(HomeFolder("f", "F", items = listOf("s:gba", "tandem:stats", "s:nds")))).single().items)
        // Without the bar both were tiles; one of them taken off the home leaves the other. Later that is the Journal's own word.
        val off = fresh.copy(barOn = false, hidden = listOf("tandem:journal"))
        assertTrue("journal" in OwnPlaces.home(now(off))); assertFalse("journal" in OwnPlaces.home(now(off, first = false)))
        // Done twice it is as done once.
        for (s in listOf(fresh, home, both)) assertEquals(now(s), now(now(s), first = false))
    }

    // --- The board of Bar icons ----------------------------------------------------------------------------------

    private fun board(s: OwnPlaces.State = fresh.copy(shop = true), at: String? = null) = BarBoard.of(s, true, at)

    @Test fun everyAppIsOnTheBoardOnce() {
        val twice = fresh.copy(shop = true, added = listOf("tandem:gallery"), dock = listOf("tandem:settings", "tandem:handbook"))
        for (s in listOf(fresh.copy(shop = true), twice)) for (spots in listOf(true, false)) for (dock in listOf(true, false)) {
            val b = BarBoard.of(s.copy(dockOn = dock), spots, null)
            assertEquals(OwnPlaces.ALL.sorted(), b.all.sorted())
        }
        assertEquals(OwnPlace.Dock, board(twice).place("settings"))
    }

    @Test fun carriedAlongTheBarAndOverTheShelf() {
        val fit = { b: BarBoard -> BarBoardFit.of(b, 640f, 260f, 22f, false) }
        var b = board(at = "plaza").copy(held = true)
        assertNull("the bar's end", b.side(-1))
        b = b.side(1)!!
        assertEquals(listOf("achievements", "plaza"), b.bar.take(2))
        b = b.line(1, fit(b))!!
        assertEquals("down is Start", OwnPlace.Start, b.place("plaza"))
        b = b.side(-1)!!
        assertEquals(OwnPlace.Dock, b.place("plaza"))
        b = b.side(-1)!!
        assertEquals(OwnPlace.Home, b.place("plaza"))
        assertEquals(OwnPlace.Bar, b.line(-1, fit(b))!!.place("plaza"))
        // Full, the bar takes no more.
        val full = board(fresh.copy(shop = true, icons = OwnPlaces.ALL.take(OwnPlaces.BAR_MOST)), at = "themes")
        assertNull(full.put("themes", OwnPlace.Bar))
        assertEquals(OwnPlaces.BAR_MOST, full.put("plaza", OwnPlace.Bar, 3)!!.bar.size)
    }

    /** Carried anywhere, and on from there, an icon leaves the wells, the bar and the size of everything as they were: in every room, however many apps there are. */
    @Test fun theBoardStandsStillAroundWhatIsCarried() {
        val rooms = listOf(640f to 260f, 560f to 300f, 470f to 330f, 430f to 380f, 300f to 420f, 640f to 190f, 420f to 170f, 400f to 200f, 300f to 330f, 260f to 300f, 620f to 130f)
        val none = fresh.copy(shop = true, icons = emptyList())
        val states = listOf(fresh, fresh.copy(shop = true), fresh.copy(shop = true, dockOn = false), none, none.copy(added = OwnPlaces.ALL.map(OwnPlaces::key)), fresh.copy(icons = OwnPlaces.ALL.take(OwnPlaces.BAR_MOST)))
        // Tandem's own number of apps, and some fewer and more: the next one added must not bring it back.
        val boards = states.map { board(it) }.flatMap { b ->
            listOf(b) + (1..4).map { n -> BarBoard(b.bar, b.wells.map { (p, l) -> p to if (p == OwnPlace.Start) l + (1..n).map { "more$it" } else l }, b.at) } +
                (1..3).map { n -> BarBoard(b.bar, b.wells.map { (p, l) -> p to if (p == OwnPlace.Start) l.drop(n) else l }, b.at) }
        }
        for ((w, h) in rooms) for (b in boards) {
            val was = BarBoardFit.of(b, w, h, 22f, false)
            for (id in b.all) for (place in OwnPlace.entries) for (then in OwnPlace.entries) {
                val there = b.copy(at = id, held = true).put(id, place) ?: continue
                val now = BarBoardFit.of(there.put(id, then) ?: continue, w, h, 22f, false)
                val where = "$w x $h, ${b.all.size} apps, $id to $place, then $then"
                assertEquals(where, was.wells, now.wells)
                assertEquals(where, was.bar, now.bar)
                assertEquals(where, was.icon, now.icon)
            }
        }
    }

    /** The rooms of the two handhelds and of one screen: the bar looks like the bar. */
    @Test fun theBarStandsInOneLine() {
        for ((w, h) in listOf(470f to 330f, 640f to 260f, 430f to 380f, 300f to 420f)) {
            val b = board()
            val f = BarBoardFit.of(b, w, h, 24f, false)
            assertEquals("$w x $h", 1, b.bar.map { f.spots.getValue(it).y }.distinct().size)
        }
    }

    /** The Library's bar has the home's apps too; putting its icons in another order leaves them where they are on every other home. */
    @Test fun theLibrarysOrderKeepsTheHomesApps() {
        val s = fresh.copy(shop = true, icons = listOf("plaza", "achievements", "settings"), added = listOf(OwnPlaces.key("journal")))
        val shown = OwnPlaces.bar(s, spots = false)
        assertTrue("$shown", "upnext" in shown && "journal" in shown)
        val now = OwnPlaces.arrange(s, listOf("achievements", "plaza") + (shown - "achievements" - "plaza"), spots = false)
        assertEquals(listOf("achievements", "plaza", "settings"), now.bar)
        assertEquals(OwnPlaces.home(s), OwnPlaces.home(now))
        for (id in OwnPlaces.home(now)) assertEquals(id, setOf(OwnPlace.Home), OwnPlaces.places(now, id))
        assertEquals("all still in the Library's bar", shown.toSet(), OwnPlaces.bar(now, spots = false).toSet())
    }

    /** In the Library, Play next moves among the icons like any other, a step at a time or carried, and stays where it was put. */
    @Test fun theHomesAppsMoveAlongTheLibrarysBar() {
        fun bar(s: OwnPlaces.State) = OwnPlaces.bar(s, spots = false)
        val shown = bar(fresh)
        assertEquals("upnext", shown.last())
        val left = OwnPlaces.along(fresh, "upnext", -1, spots = false)
        assertEquals(shown.dropLast(2) + "upnext" + shown[shown.size - 2], bar(left))
        assertEquals(fresh, OwnPlaces.along(fresh, "upnext", 1, spots = false))
        assertEquals("and back", shown, bar(OwnPlaces.along(left, "upnext", 1, spots = false)))
        var s = fresh
        repeat(shown.size - 1) { s = OwnPlaces.along(s, "upnext", -1, spots = false) }
        assertEquals(listOf("upnext") + shown.dropLast(1), bar(s))
        assertEquals(bar(s), bar(OwnPlaces.arrange(fresh, bar(s), spots = false)))
        // Nothing of it on any other home: the bar there, and Play next on the home.
        assertEquals(OwnPlaces.bar(fresh), OwnPlaces.bar(s))
        assertEquals(null, s.icons)
        assertEquals(setOf(OwnPlace.Home), OwnPlaces.places(s, "upnext"))
        // The bar put in another order there: the same here, Play next still first. One taken off, one more: no gap, none lost.
        val (one, two) = OwnPlaces.bar(fresh)
        assertEquals(listOf("upnext", two, one), bar(OwnPlaces.along(s, one, 1)).take(3))
        assertEquals(listOf("upnext", two), bar(OwnPlaces.move(s, one, OwnPlace.Start)).take(2))
        assertEquals(bar(s) + "notes", bar(OwnPlaces.move(s, "notes", OwnPlace.Bar)))
        assertFalse("upnext" in bar(OwnPlaces.move(s, "upnext", OwnPlace.Start)))
    }

    /** Whatever the room and however it is filled, no icon lies on another, leaves its ground or the board. */
    @Test fun everythingHasItsPlace() {
        val full = fresh.copy(shop = true, icons = OwnPlaces.ALL.take(8))
        val none = fresh.copy(shop = true, icons = emptyList())
        val home = none.copy(added = OwnPlaces.ALL.map(OwnPlaces::key))
        for ((w, h) in listOf(640f to 260f, 640f to 190f, 420f to 170f, 400f to 200f, 300f to 330f, 260f to 300f, 620f to 130f))
            for (s in listOf(fresh.copy(shop = true), full, none, home)) for (rtl in listOf(false, true)) for (spots in listOf(true, false)) {
                val b = BarBoard.of(s, spots, null)
                val f = BarBoardFit.of(b, w, h, 20f, rtl)
                val where = "$w x $h rtl=$rtl bar=${b.bar.size} spots=$spots icon=${f.icon}"
                val r = f.icon / 2
                assertEquals(where, b.all.toSet(), f.spots.keys)
                val all = f.spots.entries.toList()
                for (i in all.indices) for (j in 0 until i) {
                    val (p, q) = all[i].value to all[j].value
                    assertTrue("$where: ${all[i].key} on ${all[j].key}", abs(p.x - q.x) >= f.icon - 0.1f || abs(p.y - q.y) >= f.icon - 0.1f)
                }
                for (id in b.all) {
                    val g = if (id in b.bar) f.bar else f.wells.first { it.first == b.place(id) }.second
                    val p = f.spots.getValue(id)
                    assertTrue("$where: $id leaves its ground", p.x - r >= g.x - 0.1f && p.x + r <= g.x + g.w + 0.1f && p.y - r >= g.y - 0.1f && p.y + r <= g.y + g.h + 0.1f)
                    assertEquals(where, id, f.hit(p.x, p.y))
                    assertEquals("$where $id", b.place(id), f.placeAt(p.x, p.y))
                }
                for (g in f.wells.map { it.second } + f.bar) assertTrue("$where: $g leaves the board", g.x >= -0.1f && g.x + g.w <= w + 0.1f && g.y + g.h <= h + 0.1f)
            }
    }
}
