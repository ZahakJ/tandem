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
    private val unseen = setOf("Battery")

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

    private fun open(layout: String, folders: Boolean = false) {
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
        io.github.zahakj.tandem.data.IconGridStore.update { c ->
            c.copy(folders = if (!folders) emptyList() else Libraries.all.orEmpty().map { io.github.zahakj.tandem.data.HomeFolder("sys-${it.platform.id}", it.platform.name, system = it.platform.id) })
        }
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

    /** The whole picture, both screens: every second pixel, the top screen's and the other one's. */
    private fun both(save: String): Pair<IntArray, IntArray> {
        val b = SettingsClarityShot.picture(rule.activity)
        fun part(x0: Int, x1: Int): IntArray { val w = (x1 - x0) / 2; return IntArray(w * (b.height / 2)) { b.getPixel(x0 + it % w * 2, it / w * 2) } }
        val out = part(0, topWidth) to part(topWidth, b.width)
        File(dir, "$save.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        b.recycle()
        return out
    }

    /**
     * Why Icon art is where it is (StudioPlan.place): each kind of value put on the homes of games, and both screens
     * compared on the home, a system's page, All apps and the folder panel, and once more for a pack that frames covers.
     */
    private fun iconArt(layout: String) {
        open(layout)
        // Logos sway while Tandem is in use and stop where they are once idle, by the real clock: turned a little further in the
        // next picture, a logo looked narrower, as if it had come back so with its picture.
        io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(floating = false) }
        val roms = File(ThemePacks.tandemDir, "framed").apply { mkdirs() }
        File(roms, "theme.json").writeText("""{"name":"Framed","mode":"dark"}""")
        val ink = android.graphics.Paint().apply { color = android.graphics.Color.RED; style = android.graphics.Paint.Style.STROKE; strokeWidth = 60f }
        val frame = Bitmap.createBitmap(300, 420, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawRect(0f, 0f, 300f, 420f, ink) }
        val icon = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.MAGENTA) }
        fun put(b: Bitmap, to: File) { to.parentFile!!.mkdirs(); to.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        for (l in Libraries.all.orEmpty()) { put(frame, File(roms, "overlays/${l.platform.id}/overlay.png")); put(icon, File(roms, "systems/${l.platform.id}/icon.png")) }
        kotlinx.coroutines.runBlocking { ThemePacks.refresh(force = true) }
        val pack = "pack:framed"
        lateinit var plain: io.github.zahakj.tandem.data.Look
        Store.updateSettings { plain = it.look.copy(folderPopup = false).withView("grid"); it }
        val framed = plain.packParts + (pack to io.github.zahakj.tandem.data.PackParts(frames = true))
        val values = listOf("set:neon", "drawn:pixel", IconArt.pack(pack), "frames")
        fun wear(v: String) {
            Store.updateSettings { it.copy(look = if (v == "frames") IconArt.put(plain, IconArt.pack(pack)).copy(packParts = framed) else IconArt.put(plain, v)) }
            settle(1500)
            if (v == "set:neon") repeat(400) { if (Libraries.all.orEmpty().filter { it.games.isNotEmpty() }.any { ThemePacks.systemIcon(it.platform.id) == null }) { Thread.sleep(20); settle(100) } }
            settle(1500)
        }
        val big = Libraries.all!!.maxBy { it.games.size }.platform.id
        // Everything drawn once before anything is compared: a cover takes its own shape when its picture is in.
        wear("drawn:pixel"); wear("theme"); settle(4000)
        val table = ArrayList<String>()
        val shown = HashMap<Pair<String, String>, Int>()
        val places = listOf<Pair<String, () -> Unit>>("home" to {}, "page" to { Nav.goNow(Route.System(big, null)) }, "apps" to { Panels.openApps() }, "panel" to { FolderPopup.open(Route.System(big, null)) })
        for ((where, go) in places) {
            rule.runOnUiThread { go() }
            settle(3000)
            wear("theme")
            val as0 = both("icon-art-$layout-$where-theme")
            settle(2000)
            val as1 = both("icon-art-$layout-$where-theme")
            fun n(a: IntArray, b: IntArray) = a.indices.count { i -> kotlin.math.abs((a[i] shr 16 and 255) - (b[i] shr 16 and 255)) + kotlin.math.abs((a[i] shr 8 and 255) - (b[i] shr 8 and 255)) + kotlin.math.abs((a[i] and 255) - (b[i] and 255)) > 24 }
            table += "$where\tnothing changed\t${n(as0.first, as1.first)}\t${n(as0.second, as1.second)}"
            for (v in values) {
                wear(v)
                val now = both("icon-art-$layout-$where-${v.replace(':', '-')}")
                val top = n(as1.first, now.first); val other = n(as1.second, now.second)
                table += "$where\t$v\t$top\t$other"
                shown[where to v] = top + other
            }
            rule.runOnUiThread { Panels.apps = false; FolderPopup.close(); Nav.goNow(Route.Home) }
            settle(2000)
        }
        File(dir, "icon-art-$layout.tsv").writeText("place\tvalue\ttop screen, sampled px\tother screen, sampled px\n" + table.joinToString("\n") + "\n")
        Store.updateSettings { it.copy(look = plain) }
        val wrong = ArrayList<String>()
        for (v in values - "frames") { for (w in listOf("home", "page", "apps")) if (shown.getValue(w to v) > 40) wrong += "$w: $v shows, ${shown[w to v]} px"; if (shown.getValue("panel" to v) <= 40) wrong += "panel: $v shows nothing" }
        if ((shown.getValue("home" to "frames") > 40) != (layout != "spotlight")) wrong += "home: frames, ${shown["home" to "frames"]} px"
        if (shown.getValue("page" to "frames") <= 40) wrong += "page: frames show nothing"
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun iconArtCarousel() = iconArt("carousel")
    @Test fun iconArtLibrary() = iconArt("list")
    @Test fun iconArtSpotlight() = iconArt("spotlight")
    @Test fun iconArtStage() = iconArt("stage")
    @Test fun iconArtConsole() = iconArt("console")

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
     * home on the way), the next option that acts there changes nothing, and the home comes back whole. With [folders]
     * the icon grid's systems have their folders of icons, where only Games view acts: the next option has a place of its
     * own then, and the one goes over into the other without the home between them.
     * place/<layout>-film.png has every third frame, place/<layout>-film.tsv the share of the top screen that is not the home.
     */
    private fun film(layout: String, folders: Boolean = false) {
        val name = layout + if (folders) "-folders" else ""
        open(layout, folders)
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
            val was = StudioPlace.at()?.let { it.how to it.route }
            Studio.focusKnob(inside[1])
            val same = StudioPlace.at()?.let { it.how to it.route } == was
            if (same == folders) wrong += "${inside[1]} is shown ${if (same) "in the same place" else "somewhere else"}"
            val next = run("to ${inside[1]}", 18)
            if (!same && next.any { it < full * 0.6 }) wrong += "the home shows between ${inside[0]} and ${inside[1]} (%.3f)".format(next.min())
            if (same && next.any { kotlin.math.abs(it - full) > 0.05 }) wrong += "the place changes again for ${inside[1]} (%.3f to %.3f)".format(next.min(), next.max())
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
        File(dir, "$name-film.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
        File(dir, "$name-film.tsv").writeText(log.toString() + wrong.joinToString("\n", "\nWRONG\n"))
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
    @Test fun filmGridFolders() = film("grid", folders = true)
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
