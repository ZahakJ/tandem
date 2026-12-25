package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Tandem itself on both screens, as on the handheld (not the Studio's parts put together by a test), with a library of
 * many systems, some of them empty. Every option that acts inside a system is highlighted for 1.2 s, then held and its
 * values tried: a system's page has to stand on the top screen all the while, the values have to show there, and the
 * home has to be back with the next option. place/<layout>.tsv has the numbers, place/<layout>-<option>.png a picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class StudioPlaceShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "place").apply { mkdirs() } }
    private val topWidth = 960

    /** Options whose values the test's library cannot show (OptionSweepShot says the same). */
    private val unseen = setOf("Icon art", "Battery")

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    /** The top screen, every fourth pixel. */
    private fun top(save: String? = null): IntArray {
        val b = SettingsClarityShot.picture(rule.activity)
        val w = topWidth / 4; val h = b.height / 4
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[y * w + x] = b.getPixel(x * 4, y * 4)
        if (save != null) {
            val cut = Bitmap.createBitmap(b, 0, 0, topWidth, b.height)
            File(dir, "${save.replace(Regex("[^A-Za-z0-9_.-]+"), "-")}.png").outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
            cut.recycle()
        }
        b.recycle()
        return out
    }

    /** The share of the top screen that differs between two pictures. */
    private fun apart(a: IntArray, b: IntArray): Double {
        var n = 0
        for (i in a.indices) {
            val p = a[i]; val q = b[i]
            if (kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255)) > 48) n++
        }
        return n.toDouble() / a.size
    }

    private fun pageUp(): Boolean = StudioPlace.up

    /** What stands in, for the table: the panel, the page or the world, and whose. */
    private fun what(): String = StudioPlace.at()?.let { "${it.how} ${it.route.key}" } ?: "home"

    private fun open(layout: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        // Many systems, every other one without a game.
        val with = Libraries.all.orEmpty()
        val roms = File(dir, "roms").apply { mkdirs() }
        val empty = Platforms.all(ctx).filter { p -> with.none { it.platform.id == p.id } }.take(12).map { PlatformLibrary(it, emptyList(), ArtIndex(listOf(it.id), false, listOf(roms), roms)) }
        Libraries.all = buildList { for (i in 0 until maxOf(with.size, empty.size)) { empty.getOrNull(i)?.let(::add); with.getOrNull(i)?.let(::add) } }
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { topWidth.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(6000)
    }

    private fun place(layout: String) {
        open(layout)
        val table = ArrayList<String>()
        val wrong = ArrayList<String>()
        val done = HashSet<String>()
        Studio.show(); settle()
        val boards: List<String?> = Studio.spots().map { it.id } + listOf(null)
        for (board in boards) {
            if (board != null) Studio.show(spot = board) else Studio.show(tab = Studio.Tab.Tune)
            settle()
            val rows = Studio.rows().map { it.en }
            // An option that does not act inside a system, to come back to: with it the home shows.
            val homeRow = rows.firstOrNull { StudioPlan.place(it, Studio.state()) != StudioPlan.Place.Pages }
            for (en in rows) {
                if (StudioPlan.place(en, Studio.state()) != StudioPlan.Place.Pages || !done.add(en)) continue
                // No such option on this board: the parts are picked from, which shows the home too.
                if (homeRow != null) Studio.focusKnob(homeRow) else if (board != null) Studio.show() else Studio.show(tab = Studio.Tab.Share)
                settle(1200)
                val home = top()
                if (pageUp()) wrong += "$en: a page is up before it is highlighted"
                if (homeRow == null) { if (board != null) Studio.show(spot = board) else Studio.show(tab = Studio.Tab.Tune); settle() }
                Studio.focusKnob(en); settle(1200)
                val lit = top("$layout-$en")
                val up = pageUp()
                val d = apart(home, lit)
                table += "$en\thighlighted 1.2 s\t${what()}\t%.3f".format(d)
                if (!up) wrong += "$en: highlighted for 1.2 s, the top screen stays on the home"
                else if (d < 0.05) wrong += "$en: the page is up but the top screen looks like the home (%.3f)".format(d)
                // Held, and its values tried: the page stays, and two values at least look different on it.
                val options = Studio.rows().firstOrNull { it.en == en }?.options
                if (options != null && options.size > 1) {
                    Studio.tapKnob(en); settle(1200)
                    if (Studio.level == Studio.Level.Adjust) {
                        val seen = ArrayList<IntArray>()
                        for (i in options.indices) {
                            Studio.tapOption(i); settle(1200)
                            if (!pageUp()) wrong += "$en: held on ${options[i].second}, the top screen is the home"
                            seen += top()
                        }
                        val most = seen.indices.maxOf { i -> seen.indices.maxOf { j -> apart(seen[i], seen[j]) } }
                        table += "$en\tvalues tried\t${what()}\t%.3f".format(most)
                        if (most < 0.0005 && en !in unseen) wrong += "$en: no value changes the top screen (%.4f)".format(most)
                        Studio.tapB(); settle()
                    }
                }
                // The next option, one that shows on the home: the home is back.
                if (homeRow != null) {
                    Studio.focusKnob(homeRow); settle(1200)
                    if (pageUp()) wrong += "$en: the page stays after the highlight moved to $homeRow"
                }
            }
        }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        settle()
        File(dir, "$layout.tsv").writeText("option\twhen\ttop screen\tshare of the top screen changed\n" + table.joinToString("\n") + "\n" + wrong.joinToString("\n", "\nWRONG\n"))
        assertTrue("no option that acts inside a system was found on $layout", table.isNotEmpty())
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun frame(): Pair<IntArray, Bitmap> {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
        val b = SettingsClarityShot.picture(rule.activity)
        val w = topWidth / 4; val h = b.height / 4
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[y * w + x] = b.getPixel(x * 4, y * 4)
        val small = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, 0, topWidth, b.height), 320, 180, true)
        b.recycle()
        return out to small
    }

    /**
     * The change into the place and out of it, a 16 ms frame at a time: it comes once and stays (never back to the
     * home on the way), the next option that acts there changes nothing, and the home comes back whole.
     * place/<layout>-film.png has every third frame, place/<layout>-film.tsv the share of the top screen that is not the home.
     */
    private fun film(layout: String) {
        open(layout)
        Studio.show(spot = "games"); settle()
        val rows = Studio.rows().map { it.en }
        val inside = rows.filter { StudioPlan.place(it, Studio.state()) == StudioPlan.Place.Pages }
        // An option of the part that acts elsewhere, or the parts themselves where it has none: the home shows.
        val other = rows.firstOrNull { StudioPlan.place(it, Studio.state()) != StudioPlan.Place.Pages }
        fun away() { if (other != null) Studio.focusKnob(other) else Studio.show() }
        fun back(en: String) { if (other == null) Studio.show(spot = "games"); Studio.focusKnob(en) }
        away(); settle(1500)
        val home = top()
        val wrong = ArrayList<String>()
        val log = StringBuilder("frame\twhat\tshare of the top screen that is not the home\n")
        val kept = ArrayList<Bitmap>()
        var n = 0
        fun run(what: String, frames: Int): List<Double> = List(frames) { i ->
            val (px, small) = frame()
            if (i % 3 == 0) kept += small else small.recycle()
            apart(home, px).also { log.append("${n++}\t$what\t%.3f\n".format(it)) }
        }
        back(inside[0])
        val into = run("to ${inside[0]}", 36)
        val full = into.last()
        if (full < 0.2) wrong += "the place is not up after 36 frames (%.3f)".format(full)
        val risen = into.indexOfFirst { it > full * 0.6 }
        if (risen >= 0 && into.drop(risen).any { it < full * 0.4 }) wrong += "the home shows again on the way in"
        if (inside.size > 1) {
            Studio.focusKnob(inside[1])
            val next = run("to ${inside[1]}", 18)
            if (next.any { kotlin.math.abs(it - full) > 0.05 }) wrong += "the place changes again for ${inside[1]} (%.3f to %.3f)".format(next.min(), next.max())
        }
        away()
        val out = run("away", 36)
        if (out.last() > 0.02) wrong += "the home is not back after 36 frames (%.3f)".format(out.last())
        val fallen = out.indexOfFirst { it < full * 0.4 }
        if (fallen >= 0 && out.drop(fallen).any { it > full * 0.6 }) wrong += "the place shows again on the way out"
        val cols = 6
        val sheet = Bitmap.createBitmap(cols * 324, (kept.size + cols - 1) / cols * 184, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(sheet); c.drawColor(android.graphics.Color.WHITE)
        kept.forEachIndexed { i, s -> c.drawBitmap(s, (i % cols * 324).toFloat(), (i / cols * 184).toFloat(), null); s.recycle() }
        File(dir, "$layout-film.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
        File(dir, "$layout-film.tsv").writeText(log.toString() + wrong.joinToString("\n", "\nWRONG\n"))
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        settle()
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A value tried and put back with B is no change: the count of unsaved changes stays what it was. */
    @Test fun puttingBackIsNoChange() {
        open("grid")
        Studio.show(spot = "tiles"); settle()
        val layouts = Studio.rows().first { it.en == "Home layout" }.options!!
        Studio.tapKnob("Home layout"); settle()
        Studio.tapOption(layouts.indexOfFirst { it.first == "shelves" }); settle()
        Studio.tapA(); settle(2500)
        val before = Studio.changes
        assertTrue("the layout is a change: $before", before.isNotEmpty())
        Studio.show(spot = "games"); settle()
        val views = Studio.rows().first { it.en == "Games view" }.options!!
        Studio.tapKnob("Games view"); settle()
        for (i in views.indices) { Studio.tapOption(i); settle(600) }
        Studio.tapB(); settle()
        assertTrue("put back: $before, now ${Studio.changes}", Studio.changes == before)
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        settle()
    }

    @Test fun filmGrid() = film("grid")
    @Test fun filmCarousel() = film("carousel")

    @Test fun grid() = place("grid")
    @Test fun carousel() = place("carousel")
    @Test fun console() = place("console")
    @Test fun prism() = place("prism")
    @Test fun stage() = place("stage")
    @Test fun spotlight() = place("spotlight")
    @Test fun orbit() = place("orbit")
    @Test fun list() = place("list")
    @Test fun shelves() = place("shelves")
}
