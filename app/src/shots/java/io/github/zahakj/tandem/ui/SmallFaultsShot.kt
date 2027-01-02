package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What was seen wrong on a handheld, each put right: what lies over what, what the D-pad reaches, and what stands there while a page goes. Only with `-Ptandem.shots`. */
class SmallFaultsShot : OneScreenPages() {
    private val edge: (Look) -> Look = { it.copy(barStyle = "edge", dockStyle = "edge", barButtons = "line") }
    private val picture: (Look) -> Look = { edge(it).copy(gridDetails = BigPicture.ID) }
    private val keys get() = listOf("Comet Courier", "Coral Quest", "Echo Shrine", "Lantern Bay").map { "game:" + game(it).key }

    private fun home(lang: String = "en", with: (Look) -> Look) {
        go("grid", lang, then = { Store.updateSettings { it.copy(look = with(it.look.copy(theme = "pastel-night", gridAcross = 4, gridRows = 3, gridRoundness = 0.28f, barStyle = "floating", dockStyle = "bar", gridDetails = "spotlight", dockAutoHide = false))) } }) { }
        rule.runOnUiThread { val games = keys; IconGridStore.update { IconGridConfig(folders = listOf(HomeFolder("mine", "Rainy days", games)), added = games, order = games + listOf("folder:mine", "s:snes", "s:gba")) } }
        settle(1500)
    }

    private fun light(key: String) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(1200) }

    private fun at(tag: String): List<Rect> = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 1f }

    private fun says(button: String): Boolean = rule.onAllNodes(hasText(button) and hasAnyAncestor(hasTestTag("keys-foot")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun press(code: Int) { pressed(code, 4); settle(700) }

    // ---- the big picture's words and the buttons of a menu

    private fun words(lang: String, font: Float) {
        size = Size(832, 468, font); other = Size(537, 468, font)
        open(); home(lang, picture); light(keys[2])
        val rest = at("big-words").single()
        shoot("$lang $font at rest")
        rule.runOnUiThread { IconGrid.openMenu(keys[2], null) }
        val frames = ArrayList<Float>()
        frames(24) { f -> frames += at("big-words").single().bottom; if (lang == "en" && font == 1f) keep("faults/words/%03d".format(f)) }
        settle(900); shoot("$lang $font, its menu")
        val said = at("keys-foot"); val stand = at("big-words")
        rule.runOnUiThread { IconGrid.closeMenu() }; settle(900); shoot("$lang $font, closed")
        val back = at("big-words").single()
        sheetOut("faults-words-$lang-$font")
        assertEquals("one row of buttons", 1, said.size); assertEquals("one name", 1, stand.size)
        assertTrue("the words ${stand[0]} lie under the buttons ${said[0]}", stand[0].bottom + 8 <= said[0].top)
        assertTrue("the way up goes one way: $frames", frames.zipWithNext().all { (a, b) -> b <= a + 0.6f })
        assertEquals("back in their place", rest, back)
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun wordsOverTheButtons() = words("en", 1f)
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun wordsOverTheButtonsArabicLarge() = words("ar", 1.3f)

    // ---- a widget's sizes and styles

    private fun clock(span: GridSpan, next: GridSpan, order: List<String>, others: Map<String, String> = mapOf("b" to "battery")) {
        rule.runOnUiThread {
            WidgetStore.updateWidgets { listOf(Widget("c", "clock", GridWidgets.sizeFor(span), WidgetPlace.Grid)) + others.map { (id, kind) -> Widget(id, kind, GridWidgets.sizeFor(next), WidgetPlace.Grid) } }
            IconGridStore.update { IconGridConfig(added = keys + order.filter { it.startsWith("widget:") }, order = order, lanes = 3, spans = mapOf(GridWidgets.key("c") to span) + others.keys.associate { GridWidgets.key(it) to next }) }
        }
        settle(1200); light(GridWidgets.key("c"))
        rule.runOnUiThread { WidgetUi.openMenu("c", WidgetArea.Top, false) }; settle(1200)
    }

    /** One under the styles. */
    private fun toSizes() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    /** A wide one right beside it: two cells across have no room, two down do, and Right gets there. */
    @Test(timeout = 300_000) fun aSizeWithoutRoomIsPassed() {
        size = Size(832, 468); open(); home { edge(it) }
        clock(GridSpan(1, 1), GridSpan(2, 1), listOf("widget:c", keys[0], keys[1], "widget:b", keys[2], keys[3]))
        toSizes(); shoot("one cell")
        press(KeyEvent.KEYCODE_DPAD_RIGHT); shoot("Right")
        val first = GridWidgets.span("widget:c")
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        val back = GridWidgets.span("widget:c")
        rule.runOnUiThread { WidgetUi.close() }; settle(500)
        // Nothing larger has room: it says so, and both stand there faint.
        clock(GridSpan(2, 1), GridSpan(2, 1), listOf("widget:c", "widget:b", keys[1], "", "", keys[0], keys[2], keys[3]))
        toSizes(); press(KeyEvent.KEYCODE_DPAD_RIGHT); shoot("no room below")
        rule.runOnUiThread { WidgetUi.close() }; settle(500)
        sheetOut("faults-sizes")
        assertEquals(GridSpan(1, 2), first); assertEquals(GridSpan(1, 1), back)
        assertEquals("nothing moved", GridSpan(2, 1), GridWidgets.span("widget:c"))
    }

    /** Two cells across and room all round it: Right goes on to two by two. */
    @Test(timeout = 300_000) fun twoByTwoIsReached() {
        size = Size(832, 468); open(); home { edge(it) }
        clock(GridSpan(2, 1), GridSpan(1, 1), listOf("widget:c", "", "widget:b", "", "", keys[0]))
        toSizes(); shoot("2x1"); val seen = ArrayList<GridSpan>()
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_RIGHT); seen += GridWidgets.span("widget:c"); shoot("Right ${it + 1}") }
        rule.runOnUiThread { WidgetUi.close() }; settle(500); shoot("on the grid"); sheetOut("faults-two-by-two")
        assertEquals(listOf(GridSpan(1, 2), GridSpan(2, 2)), seen)
    }

    private fun panel(name: String, two: Boolean) {
        size = Size(832, 468); other = if (two) Size(537, 468) else null
        open(); home { edge(it) }
        clock(GridSpan(1, 1), GridSpan(1, 1), listOf("widget:c", "widget:b", keys[0]))
        var worst = 0; var dock = 0
        shoot("the options") { b -> worst = step(b) }
        rule.runOnUiThread { WidgetUi.close() }; settle(1200); shoot("closed") { b -> dock = step(b) }
        sheetOut("faults-panel-$name")
        assertTrue("something looks out from under the options: a step of $worst", worst <= 6)
        assertTrue("the dock is back: a step of $dock", dock > 6)
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun nothingLooksOutFromUnderAWidgetsOptions() = panel("two", true)
    @Test(timeout = 300_000) fun widgetsOptionsOneScreen() = panel("one", false)

    private fun preview(): Bitmap = at("widget-preview").first().let { r -> val all = SettingsClarityShot.picture(rule.activity); Bitmap.createBitmap(all, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt()).also { all.recycle() } }

    private fun trying(two: Boolean) {
        size = Size(832, 468); other = if (two) Size(537, 468) else null
        open(); home { edge(it) }
        WallClock.now = { 1_767_300_000_000L }
        try {
            clock(GridSpan(2, 1), GridSpan(1, 1), listOf("widget:c", "widget:b", keys[1], "", keys[0], keys[2], keys[3]))
            val rest = preview(); val a = says("A"); shoot("its own style")
            press(KeyEvent.KEYCODE_DPAD_RIGHT); press(KeyEvent.KEYCODE_DPAD_RIGHT)
            val lit = preview(); val kept = Widgets.byId("c")!!.options; shoot("another highlighted")
            toSizes(); settle(600)
            val left = preview(); val size = says("A"); shoot("on the sizes")
            rule.runOnUiThread { WidgetUi.close() }; settle(500)
            sheetOut("faults-styles-" + if (two) "two" else "one")
            assertTrue("the large picture goes along with the highlight", !lit.sameAs(rest))
            assertTrue("and back to what the widget is", left.sameAs(rest))
            assertEquals("nothing is put on before A", emptyMap<String, String>(), kept)
            if (two) { assertTrue("A chooses a style", a); assertTrue("Left and Right choose a size", !size) }
        } finally { WallClock.now = { System.currentTimeMillis() } }
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theHighlightedStyleIsTriedOn() = trying(true)
    @Test(timeout = 300_000) fun theHighlightedStyleIsTriedOnOneScreen() = trying(false)

    // ---- back from a page

    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun backIsNeverEmpty() {
        size = Size(832, 468); other = Size(537, 468)
        open(); home(with = picture); light(keys[2])
        rule.runOnUiThread { Nav.go(Route.Widgets) }; settle(1500); shoot("the page")
        assertTrue("the page's buttons", at("keys-foot").isNotEmpty())
        rule.runOnUiThread { Nav.back() }
        val said = ArrayList<String>(); var came = -1; var buttons = -1; var there = -1
        frames(40) { f ->
            keep("faults/back/%03d".format(f))
            if (came < 0 && PageAlong.turn?.front == Route.Home) came = f
            if (at("keys-foot").isNotEmpty()) buttons = f
            if (there < 0 && at("big-words").isNotEmpty()) there = f
        }
        said += "the home shows from frame $came, the page's buttons until $buttons, the picture from $there"
        settle(900); shoot("home again"); sheetOut("faults-back"); note("faults-back", said)
        assertTrue("$said", came > 0 && there in 0..came + 1)
        assertTrue("$said", buttons <= came + 1)
    }

    /** Something else is highlighted than when the home was left: the last picture stands there until the new one does. */
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun backToAnotherIsNeverEmpty() {
        size = Size(832, 468); other = Size(537, 468)
        open(); home(with = picture); light("s:snes"); shoot("before")
        rule.runOnUiThread { Nav.go(Route.Widgets) }; settle(1500)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:gba"); Nav.back() }
        var came = -1; val empty = ArrayList<Int>()
        frames(50) { f ->
            keep("faults/back-other/%03d".format(f))
            if (came < 0 && PageAlong.turn?.front == Route.Home) came = f
            if (came in 0 until f && at("big-words").isEmpty()) empty += f
        }
        settle(900); shoot("home again"); sheetOut("faults-back-other")
        assertTrue("the home came", came > 0)
        assertEquals("no frame without a picture", emptyList<Int>(), empty)
    }

    // ---- a folder over the edge

    /** Along the last pixels of the screen, under what is open: the wallpaper alone, and no step in it. */
    private fun step(b: Bitmap): Int {
        val y = Math.round((size.h - 7) * dot)
        val row = (8 until Math.round(size.w * dot) - 8).map { x -> b.getPixel(x, y).let { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 } }
        return row.windowed(9).maxOf { maxOf(it.first(), it.last()) - minOf(it.first(), it.last()) }
    }

    private fun folder(name: String, two: Boolean, with: (Look) -> Look) {
        size = Size(832, 468); other = if (two) Size(537, 468) else null
        open(); home(with = with); light("folder:mine"); shoot("the grid")
        rule.runOnUiThread { IconGrid.openFolder = "mine" }
        frames(20) { f -> keep("faults/folder-$name/%03d".format(f)) }
        settle(1200)
        var worst = 0
        shoot("the folder") { b -> worst = step(b) }
        rule.runOnUiThread { IconGrid.openFolder = null }; settle(1200); shoot("closed again")
        val dock = at(DOCK_APP_TAG).size + at("bare-hint").size
        sheetOut("faults-folder-$name")
        assertTrue("something looks out from under the folder: a step of $worst", !two || worst <= 6)
        assertTrue("the grid has its corners again", dock > 0)
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun nothingLooksOutFromUnderAFolder() = folder("edge", true, edge)
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun nothingLooksOutFromUnderAFolderFloating() = folder("bar", true) { it }
    @Test(timeout = 300_000) fun folderOneScreen() = folder("one", false, edge)

    // ---- the Spotlight's corners

    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun spotlightCorners() {
        size = Size(832, 468); other = Size(537, 468); open()
        val wrong = ArrayList<String>()
        fun pills() = at("hint-pill").filter { it.left < size.w * dot }.sortedBy { it.left }
        fun show(name: String, lang: String, strips: Int, with: (Look) -> Look) {
            go("spotlight", lang, then = { Store.updateSettings { it.copy(look = with(it.look.copy(theme = "pastel-night", spotlightRail = "left", hintsAt = "top", hintStyle = "icons", wallTop = "theme"))) } }) { }
            settle(900); shoot(name)
            if (pills().size != strips) wrong += "$name: ${pills()}"
        }
        show("two screens", "en", 2) { it }
        val two = pills(); val lit = at("rail-lit").single()
        for (l in listOf("ja", "fr")) show("$l in words", l, 2) { it.copy(hintStyle = "words") }
        // The panel's last line has the start corner here: X is under the rail at the other side.
        show("rail right", "en", 2) { it.copy(spotlightRail = "right") }
        show("ar", "ar", 2) { it }
        show("ar in words", "ar", 2) { it.copy(hintStyle = "words") }
        show("ar, rail right", "ar", 2) { it.copy(spotlightRail = "right") }
        show("further down", "en", 2) { it }
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_DOWN) }; shoot("three down")
        show("no buttons", "en", 0) { it.copy(hintsAt = "off") }
        val free = at("rail-lit").single()
        other = null; ScreenRoles.hasBottom = false
        show("one screen", "en", 2) { it }
        val one = pills()
        sheetOut("faults-spotlight")
        assertEquals("", wrong.joinToString("\n"))
        assertEquals("the cover is as large as with nothing under it", free.height, lit.height, 1f)
        for ((a, b) in two.zip(one)) { assertEquals("X and A stand where they do on one screen", b.left, a.left, 1f); assertEquals(b.right, a.right, 1f) }
    }

    // ---- the widgets page

    /** What stands beside the widgets is one step on from the first, and Right comes back. */
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun leftOfTheFirstWidget() {
        size = Size(832, 468); other = Size(537, 468); open()
        rule.runOnUiThread { WidgetUi.editorTab = 0; WidgetStore.updateWidgets { listOf(Widget("c", "clock"), Widget("b", "battery")) } }
        go("carousel", "en") { Nav.go(Route.Widgets) }
        if (WidgetUi.focused == null) press(KeyEvent.KEYCODE_DPAD_RIGHT)
        shoot("the first widget"); val first = WidgetUi.focused
        press(KeyEvent.KEYCODE_DPAD_LEFT); shoot("Left"); val left = WidgetUi.focused; val to = FocusMemory.get("widgets:0")
        press(KeyEvent.KEYCODE_DPAD_RIGHT); val back = WidgetUi.focused
        sheetOut("faults-widgets")
        assertNotNull("a widget has the highlight", first)
        assertEquals("the highlight is beside them: $to", null, left)
        assertNotNull("and comes back", back)
    }

    // ---- the dock's preview

    /** Every style of the dock is drawn over a home without one: a row of dots, not two. */
    @Test(timeout = 300_000) fun oneDockInItsPicture() {
        size = Size(832, 468); open(); home { it.copy(dockStyle = "minimal", dockBackground = false) }
        rule.runOnUiThread { Studio.show(spot = "dock", knob = "Dock style") }; settle(2000)
        rule.runOnUiThread { Studio.tapKnob("Dock style") }; settle(2000)
        // The name under the picture says where its dots are: the most of them along any line of its foot.
        val name = rule.onAllNodes(hasText("Icons only"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.first { it.width > 1f }
        var most = 0
        shoot("Dock style") { b ->
            val mid = name.center.x.toInt()
            fun along(y: Int, over: Int): Int {
                val lit = (mid - 110..mid + 110).map { x -> b.getPixel(x, y).let { maxOf(Color.red(it), Color.green(it), Color.blue(it)) > over } }
                return lit.zipWithNext().count { (p, n) -> !p && n } + if (lit.first()) 1 else 0
            }
            // The last line through the bright dots, and those just under it: a second row is smaller, fainter and a little lower.
            val foot = (name.top.toInt() downTo name.top.toInt() - 40).first { along(it, 150) == 6 }
            most = (foot..foot + 4).maxOf { along(it, 110) }
        }
        sheetOut("faults-dock")
        rule.runOnUiThread { Studio.close() }; settle(800)
        assertEquals("one row of six dots", 6, most)
    }

    // ---- Y

    /** The work of each of the first frames after Y, the middle of many, and where the longest two spend it. */
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun whatYCosts() {
        size = Size(832, 468); other = Size(537, 468); open(); home(with = picture); light(keys[2])
        val times = Array(8) { ArrayList<Double>() }; val where = Array(8) { HashMap<String, Int>() }
        val main = android.os.Looper.getMainLooper().thread
        var now = -1; var run = true
        val sampler = Thread {
            while (run) {
                val f = now
                if (f >= 0) main.stackTrace.filter { it.className.startsWith("io.github.zahakj") && !it.className.contains("Shot") && !it.className.contains("OneScreen") }.map { it.className.substringAfterLast('.') + "." + it.methodName }.distinct().take(14)
                    .forEach { synchronized(where) { where[f.coerceAtMost(7)].merge(it, 1, Int::plus) } }
                Thread.sleep(1)
            }
        }.apply { isDaemon = true; start() }
        for (turn in 0 until 40) {
            rule.runOnUiThread { IconGrid.openMenu(keys[2], null) }
            for (f in 0 until 8) { val t = System.nanoTime(); if (turn >= 8) now = f; frames(1) { }; now = -1; if (turn == 0 || turn >= 8) times[f] += (System.nanoTime() - t) / 1e6 }
            rule.runOnUiThread { IconGrid.closeMenu() }; settle(400)
        }
        run = false
        note("faults-y-cost", times.mapIndexed { f, t -> "frame $f: first time %.1f ms, middle %.1f ms".format(t.first(), t.drop(1).sorted()[t.size / 2]) + "\n" + synchronized(where) { where[f].entries.sortedByDescending { it.value }.take(28).joinToString("\n") { "    ${it.value} ${it.key}" } } })
    }
}
