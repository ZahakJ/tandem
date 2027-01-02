package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Presents and panels as they were seen wrong on a handheld with two screens, each put right. Only with `-Ptandem.shots`. */
class FoundFaultsShot : OneScreenPages() {
    private val edge: (Look) -> Look = { it.copy(theme = "pastel-night", barStyle = "edge", dockStyle = "edge", barButtons = "line", gridAcross = 4, gridRows = 3, gridDetails = "spotlight", dockAutoHide = false) }
    private val all: List<Game> get() = Libraries.all!!.flatMap { it.games }

    private fun screens(two: Boolean, font: Float = 1f) { size = Size(832, 468, font); other = if (two) Size(537, 468, font) else null }

    /** [games], and no others, are new. */
    private fun wrap(games: List<Game>) = rule.runOnUiThread {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }; NewWrap.arrived(ctx, emptyList(), emptySet(), emptySet())
        Store.updateAll(all.associate { g -> g.key to { m: GameMeta -> m.copy(playCount = 0, lastPlayed = 0, playSeconds = 0) } })
        Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }
        val keys = games.map { it.key }.toSet()
        NewWrap.arrived(ctx, Libraries.all!!, all.map { it.key }.toSet() - keys + "one that was there", emptySet())
        assertTrue("wrapped", games.all { NewWrap.has(it) } && all.none { it.key !in keys && NewWrap.has(it) })
    }

    private fun press(code: Int) { pressed(code, 4); settle(700) }
    private fun lit(): Game? = (Selection.current as? Selected.GameItem)?.game
    private fun light(key: String) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }; settle(1200) }
    private fun at(tag: String): List<Rect> = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 1f }

    private fun nodes(): List<SemanticsNode> {
        fun of(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::of)
        return rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::of)
    }
    private fun texts(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    // ---- presents

    /** Along line [y] of [r] (0 to 1), the middle half left out: the paper there. */
    private fun tone(b: Bitmap, r: Rect, y: Float): Triple<Int, Int, Int> {
        val px = (10..20).map { b.getPixel((r.left + r.width * it / 100f).toInt(), (r.top + r.height * y).toInt().coerceIn(0, b.height - 1)) }
        return Triple(px.sumOf { Color.red(it) } / px.size, px.sumOf { Color.green(it) } / px.size, px.sumOf { Color.blue(it) } / px.size)
    }

    /** The ribbon goes across the highlighted present. */
    private fun tied(b: Bitmap): Boolean {
        val r = at("rail-lit").singleOrNull() ?: return true
        // It crosses by the shorter side; a little round it, as the tile is on its way.
        val (x, y, z) = tone(b, r, 0.2f)
        return listOf(0.39f, 0.43f, 0.47f).any { h -> tone(b, r, h).let { (i, j, k) -> maxOf(kotlin.math.abs(x - i), kotlin.math.abs(y - j), kotlin.math.abs(z - k)) > 14 } }
    }

    private fun stepping(name: String, two: Boolean) {
        screens(two); open()
        go("spotlight", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night")) }; SpotlightMode.rememberSpot("col:added", "") }) {}
        val list = Collections.recentlyAdded(); wrap(list.take(8)); settle(1500)
        rule.runOnUiThread { SpotlightMode.rememberSpot("col:added", list[0].key) }
        if (lit() == null) pressed(KeyEvent.KEYCODE_DPAD_DOWN, 30)
        // To the first of the new ones: R1 through the groups until one is highlighted.
        for (i in 0 until 12) { if (lit()?.key == list[0].key) break; rule.runOnUiThread { io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.R1) }; settle(700) }
        assertEquals("on the new ones", list[0].title, lit()?.title)
        val bare = ArrayList<String>(); val again = ArrayList<String>(); var f = 0
        fun step(code: Int, turn: Int) {
            val was = NewWrap.faces.associateBy { it.key }
            pressed(code, 11) { at ->
                Thread.sleep(6)
                keep("found/steps-$name/%03d".format(f++)) { b -> if (!tied(b)) bare += "$turn:$at" }
                for (face in NewWrap.faces) was[face.key]?.let { if (it !== face) again += "$turn:$at" }
            }
        }
        for (i in 0 until 6) step(KeyEvent.KEYCODE_DPAD_DOWN, i); for (i in 6 until 12) step(KeyEvent.KEYCODE_DPAD_UP, i)
        settle(900); shoot("after"); sheetOut("found-steps-$name")
        note("found-steps-$name", listOf("$f frames, without a bow: $bare", "made anew: $again", "${GiftPictures.bytes / 1024} KB"))
        assertEquals("frames with plain paper", emptyList<String>(), bare)
        assertEquals("presents made anew as the rail steps on", emptyList<String>(), again.distinct())
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aPresentHasItsBow() = stepping("two", true)
    @Test(timeout = 300_000) fun aPresentHasItsBowOneScreen() = stepping("one", false)

    /** How light the lower screen is, its foot left out. */
    private fun light(b: Bitmap): Float {
        val l = Math.round(size.w * dot); val w = Math.round(other!!.w * dot); val h = Math.round(size.h * dot * 0.88f); var s = 0L; var n = 0
        for (y in 4 until h step 12) for (x in l + 4 until l + w - 4 step 12) { val p = b.getPixel(x, y); s += Color.red(p) + Color.green(p) + Color.blue(p); n += 3 }
        return s.toFloat() / n
    }

    /** The companion's lower part, where a name stands, in lights. */
    private fun low(b: Bitmap): IntArray {
        val l = Math.round(size.w * dot) + 4; val w = Math.round(other!!.w * dot) - 8; val t = Math.round(size.h * dot * 0.5f); val h = Math.round(size.h * dot * 0.34f)
        return IntArray(w * h).also { p -> b.getPixels(p, 0, w, l, t, w, h); for (i in p.indices) p[i] = (Color.red(p[i]) + Color.green(p[i]) + Color.blue(p[i])) / 3 }
    }
    /** How much of both names is seen in [now]: what stands out as letters in [a] alone and in [b] alone, the lesser share of the two. */
    private fun both(now: IntArray, a: IntArray, b: IntArray): Float {
        val step = 6
        fun edge(p: IntArray, i: Int) = p[i] - p[i - step]
        fun share(own: IntArray, other: IntArray): Float {
            var full = 0L; var seen = 0L
            for (i in step until now.size) if (edge(own, i) > 90 && kotlin.math.abs(edge(other, i)) < 12) { full += edge(own, i); seen += edge(now, i) }
            return if (full == 0L) 0f else seen.toFloat() / full
        }
        return minOf(share(a, b), share(b, a))
    }

    /** Opened on the upper screen, a present gives way to its game on the lower one without a dark moment; and on to the next present. */
    private fun opening(layout: String) {
        screens(true); open(); go(layout, "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) {}
        val two = listOf(game("Comet Courier"), game("Coral Quest"))
        if (layout == "grid") rule.runOnUiThread { val k = two.map { "game:" + it.key }; IconGridStore.update { IconGridConfig(added = k, order = k + listOf("s:snes", "s:gba")) } }
        wrap(if (layout == "grid") two else all.take(20)); settle(1500)
        if (layout == "grid") light("game:" + two[0].key) else for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) { if (lit() != null) break; pressed(k, 40) }
        settle(900); val g = lit()!!; assertTrue("a present is highlighted", NewWrap.has(g)); shoot("$layout, wrapped")
        val open = ArrayList<Float>()
        pressed(KeyEvent.KEYCODE_BUTTON_A, 96) { f -> Thread.sleep(8); if (f >= 52) keep("found/open-$layout/%03d".format(f)) { open += light(it) } }
        settle(900); shoot("$layout, open"); var rest = 0f; var was = IntArray(0); keep("found/open-$layout/after") { rest = light(it); was = low(it) }
        val on = ArrayList<Float>(); val between = ArrayList<IntArray>()
        pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 30) { f -> Thread.sleep(8); keep("found/open-$layout/on-%03d".format(f)) { on += light(it); between += low(it) } }
        settle(700); shoot("$layout, the next"); var next = 0f; var then = IntArray(0); keep("found/open-$layout/on-after") { next = light(it); then = low(it) }
        sheetOut("found-open-$layout"); note("found-open-$layout", listOf("opening $open then $rest", "on $on then $next, ${lit()?.title}", "names ${between.map { both(it, was, then) }}"))
        assertTrue("dark as it opens: ${open.min()} between ${open.first()} and $rest", open.min() >= 0.8f * minOf(open.first(), rest))
        if (lit()?.let(NewWrap::has) == true) assertTrue("dark on the way to the next: ${on.min()} between $rest and $next", on.min() >= 0.8f * minOf(rest, next))
        assertTrue("two names over each other: ${between.map { both(it, was, then) }}", between.all { both(it, was, then) < 0.2f })
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aPresentOpensWithoutTheDark() = opening("grid")
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aPresentOpensWithoutTheDarkCarousel() = opening("carousel")

    /** The lights of a part of the upper screen, by shares of it. */
    private fun part(b: Bitmap, l: Float, t: Float, r: Float, d: Float): IntArray {
        val x = Math.round(size.w * dot * l); val y = Math.round(size.h * dot * t); val w = Math.round(size.w * dot * (r - l)); val h = Math.round(size.h * dot * (d - t))
        return IntArray(w * h).also { p -> b.getPixels(p, 0, w, x, y, w, h); for (i in p.indices) p[i] = (Color.red(p[i]) + Color.green(p[i]) + Color.blue(p[i])) / 3 }
    }

    /** In Carousel a present's words and the next game's name, going on and back: one at a time. */
    private fun passing(two: Boolean) {
        screens(two); open(); go("carousel", "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) {}
        for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) { if (lit() != null) break; pressed(k, 40) }
        val first = lit()!!; pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 40); settle(700); val second = lit()!!
        assertTrue("two games", first.key != second.key)
        wrap(listOf(second)); settle(1500)
        val box = nodes().filter { n -> texts(n).any { it == "A new game is waiting" } && n.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 1f && it.right < size.w * dot }.maxBy { it.height }
        fun name(b: Bitmap) = part(b, 0.15f, (box.top - 12) / (size.h * dot), 0.85f, (box.bottom + 12) / (size.h * dot))
        val name = if (two) "two" else "one"; val said = ArrayList<String>()
        for ((way, code) in listOf("back" to KeyEvent.KEYCODE_DPAD_LEFT, "on" to KeyEvent.KEYCODE_DPAD_RIGHT)) {
            var was = IntArray(0); var then = IntArray(0); val between = ArrayList<IntArray>()
            keep("found/pass-$name/$way-was") { was = name(it) }
            pressed(code, 30) { f -> Thread.sleep(8); keep("found/pass-$name/$way-%03d".format(f)) { between += name(it) } }
            settle(900); keep("found/pass-$name/$way-then") { then = name(it) }
            val seen = between.map { both(it, was, then) }; said += "$way $seen"
            // A name that grows as it comes, and the art behind, count for a little.
            if (seen.any { it > 0.3f }) said += "over each other, $way"
        }
        note("found-pass-$name", said); assertEquals("names over each other", emptyList<String>(), said.filter { it.startsWith("over") })
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun oneNameAtATime() = passing(true)
    @Test(timeout = 300_000) fun oneNameAtATimeOneScreen() = passing(false)

    /** Down held past presents in Spotlight: A says Unwrap in every frame, never Play. */
    private fun holding(two: Boolean) {
        screens(two); open()
        go("spotlight", "en", then = { SpotlightMode.rememberSpot("col:added", "") }) {}
        val list = Collections.recentlyAdded(); wrap(list); settle(1500)
        rule.runOnUiThread { SpotlightMode.rememberSpot("col:added", list[0].key) }
        if (lit() == null) pressed(KeyEvent.KEYCODE_DPAD_DOWN, 30)
        for (i in 0 until 12) { if (lit()?.key == list[0].key) break; rule.runOnUiThread { io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.R1) }; settle(700) }
        assertTrue("on a present", lit()?.let(NewWrap::has) == true)
        val name = if (two) "two" else "one"; val out = ArrayList<String>(); var n = 0; val at = HashSet<String>()
        fun down(again: Int) = rule.runOnUiThread { val now = android.os.SystemClock.uptimeMillis(); rule.activity.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, again)) }
        for (i in 0 until 14) { down(i); frames(3) { f ->
            lit()?.let { at += it.key }
            keep("found/hold-$name/%03d".format(n++))
            if (lit()?.let(NewWrap::has) == true) nodes().flatMap(::texts).filter { it == "Play" }.distinct().forEach { out += "$i:$f $it" }
        } }
        rule.runOnUiThread { val now = android.os.SystemClock.uptimeMillis(); rule.activity.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0)) }
        settle(900); note("found-hold-$name", listOf("past ${at.size}", "$out"))
        assertTrue("it ran: ${at.size}", at.size > 5); assertEquals("a present says", emptyList<String>(), out)
    }
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aPresentNeverSaysPlay() = holding(true)
    @Test(timeout = 300_000) fun aPresentNeverSaysPlayOneScreen() = holding(false)

    /** What only the opened game may say. */
    private val told = listOf("1987", "Zeppelin", "Quokka", "Wombat", "1–7", "1-7", "4.6", "4.7", "Not played", "No story", "13 h", "About")

    private fun secrets(name: String, two: Boolean) {
        screens(two); open()
        Store.updateAll(all.associate { g -> g.key to { m: GameMeta -> m.copy(year = 1987, genres = listOf("Zeppelin"), developer = "Quokka Works", publisher = "Wombat House", players = "1-7", rating = 0.93f, description = "A Zeppelin story.", timeToBeat = io.github.zahakj.tandem.data.TimeToBeat(main = 13 * 3600)) } })
        val out = ArrayList<String>()
        fun look(where: String, wide: Boolean = true) {
            val g = lit(); shoot("$where: ${g?.let { if (NewWrap.has(it)) "a present" else it.title }}")
            out += nodes().flatMap(::texts).filter { t -> told.any { it in t } }.distinct().map { "$where: $it" }
        }
        fun lightOne() { for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_RIGHT)) { if (lit()?.let(NewWrap::has) == true) break; pressed(k, 40); settle(500) } }
        for ((id, _) in HomeLayouts) {
            go(id, "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night")) } }) {}
            wrapAll(); settle(1200)
            if (id == "grid") { val g = game("Comet Courier"); rule.runOnUiThread { IconGridStore.update { IconGridConfig(added = listOf("game:" + g.key), order = listOf("game:" + g.key, "s:snes")) } }; settle(900); light("game:" + g.key) }
            lightOne(); settle(700); look("home $id")
            lit()?.let { g -> rule.runOnUiThread { Nav.openMenu(g) }; settle(900); look("menu $id"); rule.runOnUiThread { Nav.closeMenus() }; settle(400) }
        }
        for ((view, _) in GameViews) {
            go("shelves", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", gameViews = mapOf("shelves" to view, "carousel" to view))) } }) { Nav.goNow(Route.System("snes")) }
            wrapAll(); settle(1200); lightOne(); settle(700); look("page $view")
        }
        // By length, year and rating: the Library's rows, what L2 and R2 say, and search.
        val long = io.github.zahakj.tandem.data.GameLength.STEPS.first { io.github.zahakj.tandem.data.GameLength.fits(it, 13 * 3600L) }
        for (by in listOf(SortOrder.Length, SortOrder.Year, SortOrder.Rating, SortOrder.Name)) {
            go("list", "en", then = { Store.updateSettings { it.copy(sort = by) } }) {}
            wrapAll(); settle(1200); lightOne(); settle(700); look("library by $by")
            rule.runOnUiThread { Nav.goNow(Route.System("snes")) }; settle(1500)
            val was = QuickJump.serial; rule.runOnUiThread { QuickJump.jump(1); if (QuickJump.serial == was) QuickJump.jump(-1) }; settle(250)
            assertTrue("R2 or L2 jumps, by $by", QuickJump.serial > was)
            val b = QuickJump.bubble; if (b != "SNES") out += "bubble by $by: $b"; settle(900)
        }
        for (f in listOf(io.github.zahakj.tandem.data.SearchFilter(length = long))) {
            go("grid", "en", then = { Store.updateSettings { it.copy(sort = SortOrder.Name) } }) { Nav.search = true }
            wrapAll(); settle(1500); rule.runOnUiThread { SearchState.filter = f; SearchState.query = ""; SearchState.inResults = true; Nav.focusTick++ }; settle(1500)
            shoot("search by length")
            out += rule.onAllNodes(androidx.compose.ui.test.hasText("About", substring = true), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::texts).distinct().map { "search: $it" }
            rule.runOnUiThread { Nav.search = false; SearchState.filter = io.github.zahakj.tandem.data.SearchFilter() }; settle(600)
        }
        rule.runOnUiThread { PlayNextUi.show() }; settle(3000); shoot("play next")
        out += rule.onAllNodes(androidx.compose.ui.test.hasText("13 h", substring = true), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::texts).distinct().map { "play next: $it" }
        rule.runOnUiThread { PlayNextUi.close() }; settle(600)
        sheetOut("found-secrets-$name"); note("found-secrets-$name", out)
        assertEquals("a present says", emptyList<String>(), out)
    }
    private fun wrapAll() = wrap(all.take(NewWrap.MOST).let { a -> (Libraries.byId("snes")!!.games + a).distinctBy { it.key }.take(NewWrap.MOST) })
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aPresentSaysItsSystemAlone() = secrets("two", true)
    @Test(timeout = 600_000) fun aPresentSaysItsSystemAloneOneScreen() = secrets("one", false)

    // ---- panels over the home

    /** Along the last pixels of the screen, under what is open: no step in it. */
    private fun step(b: Bitmap): Int {
        val y = Math.round((size.h - 7) * dot)
        val row = (8 until Math.round(size.w * dot) - 8).map { x -> b.getPixel(x, y).let { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 } }
        return row.windowed(9).maxOf { maxOf(it.first(), it.last()) - minOf(it.first(), it.last()) }
    }

    private fun panels(name: String, two: Boolean) {
        screens(two); open(); val worst = LinkedHashMap<String, Int>(); var docks = 0
        fun clear() = rule.runOnUiThread { TileEditor.close(); IconGrid.adding = false; WidgetUi.close(); GameEditor.close(); SmartFolderForm.close(); EmulatorPicker.close(); Confirm.request = null; RatingUi.cancel(); StoryReader.close() }
        for (layout in listOf("grid", "carousel", "orbit", "stage")) {
            go(layout, "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) {}
            if (layout == "grid") {
                val k = listOf("Comet Courier", "Coral Quest").map { "game:" + game(it).key }
                rule.runOnUiThread { WidgetStore.updateWidgets { listOf(Widget("c", "clock", GridWidgets.sizeFor(GridSpan(1, 1)), WidgetPlace.Grid)) }; IconGridStore.update { IconGridConfig(added = k + "widget:c", order = listOf("widget:c") + k + "s:snes") } }
                settle(1200)
            }
            val g = game("Coral Quest"); g.also { shoot("$layout") }
            val open = buildList<Pair<String, () -> Unit>> {
                if (layout == "grid") { add("edit a widget" to { TileEditor.open("widget:c", null) }); add("edit a system" to { TileEditor.open("s:snes", null) }); add("add" to { IconGrid.addFilter = null; IconGrid.adding = true }); add("add a widget" to { IconGrid.addFilter = WIDGETS; IconGrid.adding = true }) }
                add("edit a game" to { GameEditor.edit(g) }); add("widgets" to { WidgetUi.openGallery(WidgetArea.Top) }); add("smart folder" to { SmartFolderForm.openNew() })
                add("emulator" to { EmulatorPicker.open(g) }); add("story" to { StoryReader.open(g) })
            }
            for ((what, go) in open) {
                rule.runOnUiThread(go); settle(1100); shoot("$layout, $what") { b -> if (what != "story" && what != "emulator") worst["$layout, $what"] = step(b) }
                clear(); settle(700)
            }
            shoot("$layout again") { b -> if (layout == "grid") docks = step(b) }
        }
        sheetOut("found-panels-$name"); note("found-panels-$name", worst.map { "${it.key}: ${it.value}" })
        assertEquals("looks out from under", emptyMap<String, Int>(), worst.filter { it.value > 6 })
        assertTrue("the dock is back: $docks", docks > 6)
    }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun nothingLooksOutFromUnderAPanel() = panels("two", true)
    @Test(timeout = 600_000) fun nothingLooksOutFromUnderAPanelOneScreen() = panels("one", false)

    /** Every word of Add a widget's own picture is whole, for each kind, and so is the last card at the list's end. */
    private fun adding(name: String, langs: List<String>, sizes: List<Size>) {
        val cut = ArrayList<String>(); var first = true
        for (s in sizes) for (lang in langs) {
            size = s; other = null; if (first) open(); first = false
            go("grid", lang, then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) { IconGrid.addFilter = WIDGETS; IconGrid.adding = true }
            val route = IconGrid.ADD_ROUTE + ":widgets"
            val kinds = WidgetKinds.all
            for (k in listOf(kinds.first { it.id == "storage" }, kinds.first { it.id == "clock" }, kinds.first { it.id == "battery" })) {
                rule.runOnUiThread { FocusMemory.remember(route, "w:${k.id}"); Nav.focusTick++ }; settle(900)
                if (k.id != "clock") shoot("$s $lang ${k.id}")
                var named = false
                for (n in nodes()) {
                    if (n.config.getOrNull(SemanticsProperties.Text) == null || !n.layoutInfo.isPlaced) continue
                    val r = n.boundsInRoot; val whole = n.size.height.toFloat()
                    val rtl = lang == "ar"; val side = (if (s.w - 30 < 640) 230 else 300) * dot
                    val mine = r.top > 90 * dot && r.bottom < (s.h - 20) * dot && r.height > 2f && (if (rtl) r.left > s.w * dot - 30 * dot - side else r.right < 40 * dot + side)
                    // A word inside a picture drawn smaller has its own measure; those are told by their scale.
                    val drawn = n.layoutInfo.coordinates.let { c -> val a = c.localToRoot(Offset.Zero); val b = c.localToRoot(Offset(0f, c.size.height.toFloat())); b.y - a.y }
                    val full = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { l -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull()?.didOverflowHeight == true &&
                        texts(n).any { it.length > 2 } // a button's letter fills its circle by design
                    if (mine && texts(n).any { it == k.name } && r.height > 14 * dot * 0.9f) named = true
                    if (mine && whole > 0 && (full || r.height < drawn - 1.5f)) cut += "$s $lang ${k.id}: ${texts(n)} ${r.height} of $drawn"
                }
                // Its sizes and the buttons at their ends: each whole, one beside the other, inside their column.
                val sizes = rule.onAllNodes(hasTestTag("widget-size"), useUnmergedTree = true).fetchSemanticsNodes()
                val ends = nodes().filter { n -> texts(n).any { it == "L1" || it == "R1" } && n.boundsInRoot.top > 90 * dot && n.layoutInfo.isPlaced }
                val col = (if (s.w - 30 < 640) 230 else 300) * dot
                if (sizes.size > 1) {
                    if (ends.size != 2) cut += "$s $lang ${k.id}: ${ends.size} buttons by its sizes"
                    if (sizes.any { it.size.width != it.size.height || it.size != sizes[0].size || it.boundsInRoot.width < it.size.width - 1f }) cut += "$s $lang ${k.id}: sizes ${sizes.map { it.size }}"
                    val row = (sizes + ends).map { it.boundsInRoot }.sortedBy { it.left }
                    if (row.zipWithNext().any { (a, b) -> b.left < a.right } || row.last().right - row.first().left > col) cut += "$s $lang ${k.id}: the row $row"
                    if (ends.size == 2 && kotlin.math.abs(ends[0].boundsInRoot.width - ends[1].boundsInRoot.width) > 4 * dot) cut += "$s $lang ${k.id}: L1 ${ends[0].boundsInRoot} R1 ${ends[1].boundsInRoot}"
                }
                if (!named) cut += "$s $lang ${k.id}: its name isn't there"
            }
        }
        sheetOut("found-add-$name"); note("found-add-$name", cut)
        assertEquals("cut", emptyList<String>(), cut)
    }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1200dp-land-mdpi") fun addAWidgetIsWhole() = adding("usual", listOf("en", "ar"), listOf(Size(832, 468), nova, Size(960, 540)))
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun addAWidgetIsWholeLanguages() = adding("languages", listOf("de", "fr", "es", "ja", "pt"), listOf(Size(832, 468)))
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun addAWidgetIsWholeLarge() = adding("large", listOf("en", "ar", "de"), listOf(Size(832, 468, 1.3f), nova.copy(font = 1.3f)))

    /** Widgets of every size at the grid's end: none runs off it. */
    /** In Add to home the lit tile grows and has its ring: its name makes room. */
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun aNameIsClearOfTheRing() = rings(true)
    @Test(timeout = 300_000) fun aNameIsClearOfTheRingOneScreen() = rings(false)
    private fun rings(two: Boolean) {
        screens(two); open(); go("grid", "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) { IconGrid.addFilter = null; IconGrid.adding = true }
        settle(1500); shoot("add to home${if (two) "" else ", one"}"); sheetOut("found-ring-${if (two) "two" else "one"}")
        fun top(name: String) = nodes().filter { n -> texts(n).any { it == name } && n.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 1f && it.top > 90 * dot }.minBy { it.top }.top
        assertTrue("its name steps down: ${top("Recently played")} beside ${top("All apps")}", top("Recently played") - top("All apps") >= 6 * dot)
    }

    /** The Y menu as it opens, frame by frame: for the eye. */
    @Test(timeout = 300_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theMenuOpens() {
        screens(true); open(); go("grid", "en", then = { Store.updateSettings { it.copy(look = edge(it.look)) } }) {}
        val k = "game:" + game("Comet Courier").key
        rule.runOnUiThread { IconGridStore.update { IconGridConfig(added = all.take(9).map { "game:" + it.key } + k, order = listOf(k)) } }; settle(900); light(k)
        rule.runOnUiThread { IconGrid.openMenu(k, null) }; frames(40) { f -> Thread.sleep(8); keep("found/menu/%03d".format(f)) }
        assertTrue("the menu is open, its rows there", IconGrid.menu != null && ActionMenu.origin != null); shoot("menu, open"); sheetOut("found-menu")
    }

    private fun ends(name: String, scroll: String, two: Boolean) {
        screens(two); open(); val off = ArrayList<String>()
        for (across in listOf(4, 5, 6)) for (span in listOf(GridSpan(2, 1), GridSpan(2, 2), GridSpan(1, 2))) {
            go("grid", "en", then = { Store.updateSettings { it.copy(look = edge(it.look).copy(gridAcross = across, gridScroll = scroll)) } }) {}
            val k = all.take(across * 3 - 2).map { "game:" + it.key }
            rule.runOnUiThread { WidgetStore.updateWidgets { listOf(Widget("c", "clock", GridWidgets.sizeFor(span), WidgetPlace.Grid)) }; IconGridStore.update { IconGridConfig(added = k + "widget:c", order = k + "widget:c", spans = mapOf("widget:c" to span)) } }
            settle(1200)
            fun whole(how: String) {
                val name = "$across across, ${span.w} by ${span.h}, $how"; shoot(name)
                val c = ActionMenu.origin?.takeIf { it.isAttached } ?: run { off += "$name: nowhere"; return }
                val seen = c.boundsInRoot(); val a = c.localToRoot(Offset.Zero); val b = c.localToRoot(Offset(c.size.width.toFloat(), c.size.height.toFloat()))
                // Four across, two lines are higher than the grid itself: it fills the grid then.
                val high = minOf(b.y - a.y, size.h * dot * 0.68f)
                if (seen.width < b.x - a.x - 2 || seen.height < high - 2) off += "$name: $seen of ${b - a}"
            }
            light("widget:c"); whole("handed the highlight")
            light(k.first()); light(k[k.size - 2])
            for (i in 0 until 3) { if (FocusMemory.get(Route.Home.key) == "widget:c") break; press(if (scroll == "vertical") KeyEvent.KEYCODE_DPAD_RIGHT else if (i == 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_DOWN) }
            if (FocusMemory.get(Route.Home.key) == "widget:c") whole("stepped to")
        }
        sheetOut("found-ends-$name"); note("found-ends-$name", off)
        assertEquals("widgets cut off", emptyList<String>(), off)
    }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun widgetsAtTheEnd() = ends("across", "horizontal", true)
    @Test(timeout = 600_000) fun widgetsAtTheEndDown() = ends("down", "vertical", false)
}
