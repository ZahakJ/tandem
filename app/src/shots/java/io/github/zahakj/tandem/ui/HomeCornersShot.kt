package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** The homes' buttons in the lower corners ([HomeCorners]): beside the dock, clear of it at every size, and steady as the highlight moves. Only with `-Ptandem.shots`. */
class HomeCornersShot : OneScreenPages() {
    private val wrong = ArrayList<String>()
    private val layouts = listOf("carousel", "stage", "spotlight", "console", "orbit", "prism", "shelves", "list")

    private fun home(layout: String, lang: String = "en", apps: Int = 3, wall: String? = null, with: (Look) -> Look = { it }) {
        go(layout, lang, then = {
            HomeStore.updateSettings { it.copy(showDock = true, dock = BuiltInApps.all.take(apps).map { a -> a.key }) }
            val w = if (wall == null) "theme" else "file:" + WordsOnArt.art(File(rule.activity.filesDir, "walls").apply { mkdirs() }, wall).path
            Store.updateSettings { it.copy(look = with(it.look.copy(dockCount = 8, dockStyle = "bar", dockTop = false, hintsAt = "top", hintStyle = "icons", wallTop = w))) }
        }) { }
        settle(900)
    }

    private fun at(tag: String): List<Rect> = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 1f && it.left < size.w * dot }

    /** The strips of the home's corners: clear of the dock, of each other and of the screen's edge. */
    private fun check(name: String, strips: Int? = null) {
        val pills = at("hint-pill"); val dock = at(DOCK_APP_TAG)
        if (strips != null && pills.size != strips) wrong += "$name: ${pills.size} strips, $pills"
        for (p in pills) {
            if (p.left < 4 || p.right > size.w * dot - 4 || p.bottom > size.h * dot - 4) wrong += "$name: $p is on the screen's edge"
            dock.firstOrNull { it.overlaps(p) }?.let { wrong += "$name: $p lies on the dock's $it" }
        }
        for ((i, p) in pills.withIndex()) pills.drop(i + 1).firstOrNull { it.overlaps(p) }?.let { wrong += "$name: $p lies on $it" }
        // One in each corner: of one height, and every button on one line.
        if (pills.size > 1 && (pills.maxOf { it.top } - pills.minOf { it.top } > 1f || pills.maxOf { it.bottom } - pills.minOf { it.bottom } > 1f)) wrong += "$name: the strips aren't level, $pills"
        val lines = pills.flatMap(::hints).map { it.center.y }
        if (lines.isNotEmpty() && lines.max() - lines.min() > 1f) wrong += "$name: the buttons aren't level, $lines"
        at(LIBRARY_PANE_TAG).firstOrNull { c -> pills.any { it.overlaps(c.inflate(4f)) } }?.let { wrong += "$name: a strip touches the game's card, $it" }
        apart(name)
        shoot(name)
    }

    /** The buttons in [strip], from left to right. */
    private fun hints(strip: Rect): List<Rect> = at("button-hint").filter { strip.contains(it.center) }.sortedBy { it.left }

    /** No button of a strip lies on the next or touches it. */
    private fun apart(name: String) {
        for (p in at("hint-pill")) hints(p).zipWithNext().filter { (a, b) -> b.left - a.right < 6f }.forEach { (a, b) -> wrong += "$name: ${b.left - a.right} between $a and $b" }
    }

    private fun run(title: String?) {
        val f = RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        val now = listOfNotNull(title).map { RunningGame("one.player", "Player", game(it), 1_700_000_000_000L) }
        @Suppress("UNCHECKED_CAST")
        rule.runOnUiThread { (f.get(RunningGames) as androidx.compose.runtime.MutableState<List<RunningGame>>).value = now }
    }

    /** The highlighted game runs, whichever it is: its name. Some homes bring a running game to the front, so it is asked again. */
    private fun runs(name: String): String? {
        repeat(6) {
            val on = (Selection.current as? Selected.GameItem)?.game
            if (on != null) { run(on.title); settle(600); if ((Selection.current as? Selected.GameItem)?.game?.let(::runningOf) != null) { run(on.title); settle(100); return on.title } } else settle(600)
        }
        wrong += "$name: no running game is highlighted"
        return null
    }

    private fun done(name: String) { sheetOut(name); assertEquals("", wrong.joinToString("\n")) }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        for (l in layouts) {
            home(l); check(l)
            home(l, apps = 8); check("$l, a full dock")
            home(l, "ar") { it.copy(theme = "paper") }; check("$l ar")
            home(l, wall = "pale") { it.copy(hintStyle = "words") }; check("$l in words, pale")
        }
        home("carousel") { it.copy(dockTop = true) }; check("carousel, dock on top")
        home("carousel") { it.copy(dockStyle = "shelf") }; check("carousel, shelf")
        home("spotlight") { it.copy(spotlightRail = "right") }; check("spotlight, rail right")
        home("carousel") { it.copy(xButton = "swap") }; check("carousel, X swaps")
        for (l in layouts - setOf("console", "orbit", "prism")) { home(l); runs("$l, running"); check("$l, running") }
        run(null)
        done("corners-two")
    }

    @Test(timeout = 600_000) fun oneScreen() {
        size = Size(854, 480)
        open()
        for (s in listOf(Size(854, 480), Size(640, 480), Size(640, 480, 1.3f), Size(569, 427))) {
            size = s
            for (l in layouts) { home(l); check("$l $s") }
            home("carousel", apps = 8); check("carousel $s, a full dock")
            home("carousel", "ar", apps = 1); check("carousel $s ar")
            for (l in listOf("carousel", "stage", "spotlight")) { home(l); runs("$l $s, running"); check("$l $s, running") }
            run(null)
        }
        done("corners-one")
    }

    /** Frame by frame: [keys] one after the other. The end strip never leaves its corner, and no button of it lies on another. [away]: it may be gone for a while. */
    private fun film(name: String, layout: String, keys: List<Int>, away: Boolean = false) {
        open()
        home(layout)
        var n = 0
        val ends = ArrayList<Float>()
        for (k in keys) {
            val many = arrayListOf(at("button-hint").size)
            pressed(k, 24) {
            val frame = "$name/%03d".format(n++)
            keep("corners/$frame")
            apart(frame)
            val end = at("hint-pill").maxOfOrNull { it.right }
            if (end != null || !away) ends += end ?: 0f
            many += at("button-hint").size
            }
            // A hint there before and after a step is there all the way.
            if (!away && many.min() < minOf(many.first(), many.last())) wrong += "$name: hints per frame of $k: $many"
        }
        if (ends.distinct().size != 1) wrong += "$name: the end strip ends at ${ends.distinct()}"
        if (Selection.current !is Selected.GameItem) wrong += "$name: not back on a game, ${Selection.current}"
        assertEquals("", wrong.joinToString("\n"))
    }

    private val right = KeyEvent.KEYCODE_DPAD_RIGHT
    private val left = KeyEvent.KEYCODE_DPAD_LEFT
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    /** Along the covers, down to the dock and along it, and up again. */
    private val along = listOf(right, right, down, right, right, up, left)

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun filmTwo() { size = Size(832, 468); other = Size(537, 468); film("two", "carousel", along) }
    @Test(timeout = 600_000) fun filmOne() { size = Size(854, 480); film("one", "carousel", along) }
    /** Up into the top bar, along it and back down to the covers. */
    @Test(timeout = 600_000) fun filmTop() { size = Size(854, 480); film("top", "carousel", listOf(right, up, right, left, down, left), away = true) }
    @Test(timeout = 600_000) fun filmStage() { size = Size(854, 480); film("stage", "stage", along) }
    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun filmSpotlight() { size = Size(832, 468); other = Size(537, 468); film("spotlight", "spotlight", listOf(down, down, down, up, up)) }

    /** Y on a game that runs: its hint turns into the question where it stands, whole and as bright in every frame. */
    private fun close(name: String) {
        open()
        for (l in listOf("carousel", "stage", "spotlight")) {
            home(l)
            val title = runs("$name $l") ?: continue
            val seen = ArrayList<Int>(); val wide = ArrayList<Float>()
            val before = at("hint-pill").maxOf { it.width }
            rule.runOnUiThread { RunningClose.cancel(); Buttons.press(Button.Y) }
            frames(30) { f ->
                // Tandem looks for itself what runs, and finds nothing here.
                run(title)
                val frame = "$name-$l/%03d".format(f)
                val y = rule.onAllNodes(hasText("Y") and hasAnyAncestor(hasTestTag("button-hint")), useUnmergedTree = true).fetchSemanticsNodes()
                    .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.firstOrNull { it.width > 1f && at("hint-pill").any { p -> p.contains(it.center) } }
                var lit = 0
                keep("corners/$frame") { b -> lit = if (y == null) 0 else brightest(b, y) }
                // (That look came in this very frame: the strip is a game's that doesn't run.)
                if (io.github.zahakj.tandem.RunningGames.list.isEmpty()) return@frames
                seen += lit
                wide += at("hint-pill").maxOf { it.width }
                apart(frame)
            }
            if (!RunningClose.armed("one.player")) wrong += "$name $l: Y didn't ask"
            if (wide.last() < before + 20f) wrong += "$name $l: the question isn't in the strip, $before $wide"
            if (seen.min() < seen.max() * 0.9f) wrong += "$name $l: Y fades away as it asks, $seen"
            // (Beside the dock there may be no room for it all: then the row is set a little smaller, as it asks and not midway.)
            if (wide.zipWithNext().any { (a, b) -> b < a - 1f }) wrong += "$name $l: the strip goes back and forth, $wide"
            // The time to answer runs out: the strip comes together again, and the question's color goes once, never back.
            rule.runOnUiThread { RunningClose.cancel() }
            val peach = ArrayList<Int>(); val back = ArrayList<Float>()
            frames(24) { f ->
                run(title)
                val frame = "$name-$l/out-%03d".format(f)
                var n = 0
                keep("corners/$frame") { b -> n = at("hint-pill").maxByOrNull { it.right }?.let { warm(b, it) } ?: 0 }
                // (That look came in this very frame: the strip is a game's that doesn't run.)
                if (io.github.zahakj.tandem.RunningGames.list.isEmpty()) return@frames
                peach += n
                back += at("hint-pill").maxOf { it.width }
                apart(frame)
            }
            if (peach.zipWithNext().any { (a, b) -> b > a + peach.max() / 12 }) wrong += "$name $l: the question's color comes back, $peach"
            // (Its words get their full size back as it begins, where there was no room for it: some pixels, once.)
            if (back.drop(2).zipWithNext().any { (a, b) -> b > a + 1f } || back.max() > back.first() + 14f) wrong += "$name $l: the strip grows again, $back"
            if (back.last() > before + 1f) wrong += "$name $l: the strip stays wide, $before $back"
        }
        run(null)
        assertEquals("", wrong.joinToString("\n"))
    }

    /** How many points in [r] have the close's peach. */
    private fun warm(b: Bitmap, r: Rect): Int {
        var n = 0
        for (y in r.top.toInt().coerceAtLeast(0)..r.bottom.toInt().coerceAtMost(b.height - 1)) for (x in r.left.toInt().coerceAtLeast(0)..r.right.toInt().coerceAtMost(b.width - 1)) {
            val p = b.getPixel(x, y); if ((p shr 16 and 255) - (p and 255) > 24) n++
        }
        return n
    }

    private fun brightest(b: Bitmap, r: Rect): Int {
        var most = 0
        for (y in r.top.toInt()..r.bottom.toInt().coerceAtMost(b.height - 1)) for (x in r.left.toInt()..r.right.toInt().coerceAtMost(b.width - 1)) {
            val p = b.getPixel(x, y); most = maxOf(most, ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10)
        }
        return most
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun closeTwo() { size = Size(832, 468); other = Size(537, 468); close("close-two") }
    @Test(timeout = 600_000) fun closeOne() { size = Size(854, 480); close("close-one") }
}
