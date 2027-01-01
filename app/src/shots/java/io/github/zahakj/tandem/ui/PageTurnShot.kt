package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * Tandem itself on both screens (the bottom one beside the top one), taken through its page changes a 16 ms frame at a
 * time. For every frame it works out how much of the page leaving and of the page coming can be seen, from the
 * pictures: two pages at once, or neither, fails. turn/<name>.png is the strip, turn/<name>.txt the numbers.
 * In classes that run side by side, all of them named ...PageTurnShot.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
abstract class PageTurns {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "turn").apply { mkdirs() } }

    protected val wrong = ArrayList<String>()

    protected val log = StringBuilder()

    protected fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    protected fun shot() = SettingsClarityShot.picture(rule.activity)

    /** What stands out from its surroundings in [r] of [b], a quarter of the size: words and edges, not the wallpaper. */
    protected fun detail(b: Bitmap, r: Rect): FloatArray {
        val w = r.width() / 4; val h = r.height() / 4
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(b, r, Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        small.recycle()
        val g = FloatArray(w * h) { val c = px[it]; ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3f }
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0f; var n = 0
            for (yy in maxOf(0, y - 3)..minOf(h - 1, y + 3)) for (xx in maxOf(0, x - 3)..minOf(w - 1, x + 3)) { sum += g[yy * w + xx]; n++ }
            out[y * w + x] = g[y * w + x] - sum / n
        }
        return out
    }

    protected fun dot(a: FloatArray, b: FloatArray): Double { var s = 0.0; for (i in a.indices) s += a[i] * b[i]; return s }

    /** How much of [a] and of [b] is in [f] (least squares), or null where the two are too alike to tell apart. */
    protected fun parts(f: FloatArray, a: FloatArray, b: FloatArray): Pair<Double, Double>? {
        val aa = dot(a, a); val bb = dot(b, b); val ab = dot(a, b)
        val det = aa * bb - ab * ab
        if (det < 0.5 * aa * bb || aa < 2000 || bb < 2000) return null
        val fa = dot(f, a); val fb = dot(f, b)
        return (fa * bb - fb * ab) / det to (fb * aa - fa * ab) / det
    }

    protected val top = Rect(0, 26, 960, 540)

    /**
     * Without the row of buttons along its foot: that one belongs to no page. It has the new page's buttons while the old
     * page still leaves, so the new page counted as partly there before any of it was.
     */
    protected val bottom = Rect(960, 0, 1580, 476)

    /** All of the other screen, its row of buttons too: turned round, that is the home's from first to last. */
    protected val details = Rect(960, 0, 1580, 540)

    /** The side of a place [missing] asks about (a quarter of the size, as [detail]), and the frames the home surely takes to go. */
    private val PLACE = 10
    protected val LEAVES = 5

    /** All that is kept of a frame: its measurements and a small picture. The whole one is let go at once. */
    protected inner class Frame(whole: Bitmap) {
        private val up = detail(whole, top)
        private val low = detail(whole, bottom)
        private val all = detail(whole, details)
        val small: Bitmap = Bitmap.createScaledBitmap(whole, 790, 270, true)
        init { whole.recycle() }
        fun of(side: String) = when (side) { "top" -> up; "details" -> all; else -> low }
    }

    /** How much of what [f] shows is in neither [a] nor [b]; nothing for a frame with too little on it to say. */
    protected fun other(f: FloatArray, a: FloatArray, b: FloatArray): Double? {
        val ff = dot(f, f)
        if (ff < 4000) return null
        val aa = dot(a, a); val bb = dot(b, b); val ab = dot(a, b)
        val det = aa * bb - ab * ab
        val fa = dot(f, a); val fb = dot(f, b)
        if (det < 0.05 * aa * bb) return 1 - fa * fa / aa / ff
        val pa = (fa * bb - fb * ab) / det; val pb = (fb * aa - fa * ab) / det
        return 1 - (pa * fa + pb * fb) / ff
    }

    /**
     * The places of the home ([a]) that are not in [f] while the rest of it is: a row of buttons that blinks off, words that
     * jumped for one. Nothing for a frame with too little on it to say. [wide]: how wide the picture is; [from]: the first line asked about.
     */
    protected fun missing(f: FloatArray, a: FloatArray, wide: Int, from: Int = 0): List<String> {
        val aa = dot(a, a)
        if (dot(f, f) < 0.05 * aa) return emptyList()
        val whole = dot(f, a) / aa
        val out = ArrayList<String>()
        for (y0 in from..a.size / wide - PLACE step PLACE) for (x0 in 0..wide - PLACE step PLACE) {
            var own = 0.0; var got = 0.0
            for (y in y0 until y0 + PLACE) for (x in x0 until x0 + PLACE) { val i = y * wide + x; own += a[i] * a[i]; got += a[i] * f[i] }
            if (own > 3000 && got / own < whole * 0.4) out += "${x0 * 4},${y0 * 4}"
        }
        return if (whole < 0.05) listOf("all of it") else out
    }

    /**
     * What the home's strips of buttons on the top screen say, for a screen reader too. Not Settings' own: kept ready behind
     * the home, it has words nobody sees yet, and counted with the home's they hid a word of it that did change.
     */
    protected fun saidOnTop(): Set<String> = said { it < 960f }

    /** The same on the other screen. */
    protected fun saidBelow(): Set<String> = said { it >= 960f }

    private fun said(at: (Float) -> Boolean): Set<String> {
        val strip = androidx.compose.ui.test.hasTestTag("hint-pill") or androidx.compose.ui.test.hasTestTag("bare-hint")
        val behind = androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("kept:${Route.Settings.key}"))
        return rule.onAllNodes((strip or androidx.compose.ui.test.hasAnyAncestor(strip)) and !behind, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.boundsInRoot.width > 0f && at(it.boundsInRoot.left) }
            .flatMap { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() } + n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.map { it.text } }.toSet()
    }

    /** As on a first opening after a start: no picture read or decoded yet. */
    protected fun cold() {
        HomeLayoutsShot().loader()
        for (n in listOf("known", "last", "sizes")) CoverArts::class.java.getDeclaredField(n).apply { isAccessible = true }.get(CoverArts).let { (it as MutableMap<*, *>).clear() }
        CoverArts::class.java.getDeclaredField("warmedFor").apply { isAccessible = true }.set(CoverArts, null)
    }

    /**
     * [then]: presses during the change, by frame. The page it ends on is taken once it has settled. [only]: nothing
     * but the page left and the page opened ever shows on that screen (a third page, one of them scrolled elsewhere).
     * [together]: both screens change at the same time. [stays]: the frames the home surely takes to go. [keeps]: turned
     * round before it had gone, the other screen shows what it had from first to last. [ticks]: the device's clock runs
     * along, which tells presses that follow each other quickly.
     */
    protected fun change(name: String, frames: Int = 18, strict: Boolean = true, only: List<String> = emptyList(), together: Boolean = true, shared: Double = 0.35, dark: Int = 2, then: Map<Int, () -> Unit> = emptyMap(), leavesHome: Boolean = false, stays: Int = LEAVES, keeps: Boolean = false, ticks: Boolean = false, go: () -> Unit) {
        val a = Frame(shot())
        val said = if (leavesHome) saidOnTop() else emptySet()
        go()
        Snapshot.sendApplyNotifications()
        val list = ArrayList<Frame>()
        for (i in 0 until frames.coerceAtMost(24)) {
            then[i]?.let { it(); Snapshot.sendApplyNotifications() }
            rule.mainClock.advanceTimeByFrame()
            if (ticks) org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(16))
            list += Frame(shot())
            // While the home is the page that shows, it says what it said: no button changes its word on the way out.
            if (leavesHome && PageAlong.turn?.front == Route.Home) (saidOnTop() - said).let { if (it.isNotEmpty()) wrong += "$name frame $i: the home now says $it" }
        }
        settle()
        val b = Frame(shot())
        // The home stays as it was until it has gone; turned round, the other screen never had anything else.
        if (leavesHome || keeps) for (side in if (!leavesHome) listOf("details") else if (ScreenRoles.alone) listOf("top") else listOf("top", "details")) {
            val wide = (if (side == "top") top else details).width() / 4
            val away = list.map { missing(it.of(side), a.of(side), wide, if (side == "top") 14 else 0) }
            log.append("$name $side misses: ").append(away.joinToString(" ") { "${it.size}" }).append('\n')
            val ends = if (then.isNotEmpty() && side == "details") list.size else stays
            away.take(ends).forEachIndexed { i, m -> if (m.isNotEmpty() && !(side == "top" && "prism" in name)) wrong += "$name $side frame $i: gone or moved, ${m.size} places: ${m.take(6)}" }
        }
        val spans = HashMap<String, IntRange>()
        for (side in listOf("top", "bottom")) {
            val seen = list.map { parts(it.of(side), a.of(side), b.of(side)) }
            if (side in only) {
                val rest = list.map { other(it.of(side), a.of(side), b.of(side)) }
                log.append("$name $side else: ").append(rest.joinToString(" ") { v -> v?.let { "%.2f".format(it) } ?: "-" }).append('\n')
                // A list's faded edge begins as the albums come: these pictures, drawn without a graphics chip, miss the
                // list for that one frame. What is left then is the header and the row, about a twentieth of the page.
                val edges = name == "gallery-grid"
                rest.forEachIndexed { i, v -> if (v != null && v > 0.6 && !(edges && seen[i]?.let { it.first < 0.05 && it.second in 0.04..0.6 } == true)) wrong += "$name $side frame $i: something else (%.2f)".format(v) }
            }
            log.append("$name $side: ").append(seen.joinToString(" ") { p -> p?.let { "%.2f/%.2f".format(it.first, it.second) } ?: "alike" }).append('\n')
            if (!strict || then.isNotEmpty()) continue
            // Half gone, and half there: half of what shows of it by the end of the change. A page may still bring small
            // things after that (the Start panel's top screen ends at 0.6), and half of the whole would be its last step.
            val end = seen.lastOrNull()?.second ?: 1.0
            if (end < 0.5 && side == "top") wrong += "$name $side: the page is only %.2f there at the end".format(end)
            val from = seen.indexOfFirst { it != null && it.first < 0.5 }
            // The bottom screen may show nearly the same for both, then there is nothing to time.
            val to = if (end < 0.5) -1 else seen.indexOfFirst { it != null && it.second > end / 2 }
            if (from >= 0 && to >= 0) spans[side] = from..to
            var blank = 0
            seen.forEachIndexed { i, p ->
                // The bottom screen may well show the same for both.
                if (p == null) { if (side == "top") wrong += "$name frame $i: the pages can't be told apart"; return@forEachIndexed }
                // What both pages have in common (the wallpaper's own detail) counts for a tenth or so in each.
                if (minOf(p.first, p.second) > shared) wrong += "$name $side frame $i: both pages (%.2f, %.2f)".format(p.first, p.second)
                // The first two frames of a page are faint and a touch larger: too little to measure (onlyOnePage does).
                blank = if (maxOf(p.first, p.second) < 0.05) blank + 1 else 0
                if (blank > dark) wrong += "$name $side frame $i: neither page (%.2f, %.2f)".format(p.first, p.second)
            }
        }
        val up = spans["top"]; val low = spans["bottom"]
        if (together && up != null && low != null) {
            log.append("$name frames: top $up, bottom $low\n")
            // The friend on the Plaza's bottom screen sways: from one frame to the next they are not the same picture.
            val sways = name == "page-plaza-back"
            if (!sways && abs(up.first - low.first) > 2 || abs(up.last - low.last) > 2) wrong += "$name: top $up, bottom $low"
        }
        val pick = listOf(a) + list + b
        val cols = 4; val w = 790; val h = 270
        val sheet = Bitmap.createBitmap(cols * (w + 6), (pick.size + cols - 1) / cols * (h + 6), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(android.graphics.Color.WHITE)
        val p = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        pick.forEachIndexed { i, s ->
            val x = i % cols * (w + 6); val y = i / cols * (h + 6)
            c.drawBitmap(s.small, x.toFloat(), y.toFloat(), p)
            s.small.recycle()
        }
        File(dir, "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }

    protected fun open(layout: String, tag: String = "en", more: () -> Unit = {}) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        more()
        // Nothing left open by the test before.
        closeOwn()
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null; TopBarFocus.returnTo = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        // Handed out anew: what held the focus in that test is gone.
        Nav.focusTick++
        io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.Home
        // The clock begins again with each test.
        Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, 0L)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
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

    /** Play next, the Journal, Achievements and Stats aren't routes: each closes itself. Whether one was open. */
    protected fun closeOwn(): Boolean {
        val was = Places.open
        Places.closeAll()
        return was
    }

    protected fun visit(r: Route) { Nav.goNow(r); settle(); Nav.back(); settle() }

    protected fun done(name: String) {
        File(dir, "$name.txt").writeText(log.toString() + wrong.joinToString("\n", "\nWRONG\n"))
        closeOwn()
        while (Nav.back()) Unit
        if (Studio.open) Studio.close()
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    protected fun home(layout: String, tag: String = "en", more: () -> Unit = {}) {
        val id = "$layout-$tag"
        open(layout, tag, more)
        visit(Route.Settings)
        change("$id-to-settings", leavesHome = true) { Nav.goNow(Route.Settings) }
        change("$id-back") { Nav.back() }
        change("$id-twice", then = mapOf(3 to { Nav.back() }, 6 to { Nav.goNow(Route.Settings) }, 12 to { Nav.back() }), leavesHome = true) { Nav.goNow(Route.Settings) }
        done("home-$id")
    }

    /**
     * The other screen over a second and more of a page change: it goes from what it had to what it ends on, once. What
     * leaves never comes back, what comes never goes, nothing else shows between them, and when both are the same it
     * stays. [at]: what happens on the way, by frame. [by]: the frame it is done at, nearly. [moves]: how much what it shows moves by itself.
     * [round]: the page is turned round before it has gone, so what had begun to leave does come back.
     * [without]: a part of the other screen left out, for what sways there all the time (measured in quarters, as [detail]).
     */
    protected fun once(name: String, frames: Int = 80, moves: Double = 0.2, without: Rect? = null, at: Map<Int, () -> Unit> = emptyMap(), by: Int? = null, round: Boolean = false, go: () -> Unit) {
        val a = Frame(shot())
        val clock = java.time.Duration.ofMillis(16)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1))
        go()
        Snapshot.sendApplyNotifications()
        val list = ArrayList<Frame>()
        for (i in 0 until frames) {
            at[i]?.let { it(); Snapshot.sendApplyNotifications() }
            rule.mainClock.advanceTimeByFrame()
            org.robolectric.shadows.ShadowSystemClock.advanceBy(clock)
            list += Frame(shot())
        }
        settle(3000)
        val b = Frame(shot())
        val wide = bottom.width() / 4
        fun low(f: Frame) = f.of("bottom").let { d -> if (without == null) d else FloatArray(d.size) { if (without.contains(it % wide, it / wide)) 0f else d[it] } }
        val old = low(a); val new = low(b)
        val aa = dot(old, old); val bb = dot(new, new); val ab = dot(old, new)
        val same = aa < 2000 || bb < 2000 || ab * ab > 0.9 * aa * bb
        var least = 1.0; var most = 0.0
        val before = wrong.size
        list.forEachIndexed { i, f ->
            val now = low(f)
            if (same) {
                val here = dot(now, old) / aa
                log.append(" %.2f".format(here))
                if (here < 0.8 * dot(low(list[0]), old) / aa) wrong += "$name frame $i: the same thing dims (%.2f)".format(here)
                return@forEachIndexed
            }
            val det = aa * bb - ab * ab
            val was = (dot(now, old) * bb - dot(now, new) * ab) / det
            val comes = (dot(now, new) * aa - dot(now, old) * ab) / det
            log.append(" %.2f/%.2f".format(was, comes))
            if (!round && was > least + moves) wrong += "$name frame $i: the old view comes back (%.2f after %.2f)".format(was, least)
            // The pictures' list is missed for one frame as it comes, as in change.
            val edges = name.endsWith("gallery") && i > 0 && i + 1 < list.size && comes < 0.2 && most in 0.2..0.7
            if (comes < most - moves && !edges) wrong += "$name frame $i: the new view goes (%.2f after %.2f)".format(comes, most)
            least = minOf(least, was); most = maxOf(most, comes)
            // Between two pages the other screen is dark but for its hints, which stay: with a quarter of a page's light or
            // less on it, a frame is that and not a third view.
            other(now, old, new)?.let { if (!edges && it > 0.6 && dot(now, now) > 0.25 * minOf(aa, bb)) wrong += "$name frame $i: something else (%.2f)".format(it) }
        }
        if (by != null) {
            if (same) wrong += "$name: nothing to see change"
            else { val now = low(list[by]); val comes = (dot(now, new) * aa - dot(now, old) * ab) / (aa * bb - ab * ab); 
                // All there: more of it than of the old one, and as it is ten frames on (the picture and the logo never stop
                // drifting, so it is never quite as it is seconds later).
                val on = low(list[by + 10]); val like = dot(now, on) / kotlin.math.sqrt(dot(now, now) * dot(on, on))
                if (comes < 0.6 || like < 0.97) wrong += "$name: not there by frame $by (%.2f, %.3f)".format(comes, like) }
        }
        // One line for each thing gone wrong, not one for each frame of it.
        wrong.subList(before, wrong.size).groupBy { it.substringAfter(": ").substringBefore(" (") }.values.flatMap { it.drop(1) }.let { more -> wrong.removeAll(more.toSet()) }
        log.append("  = $name${if (same) " (the same)" else ""}\n")
        val pick = listOf(a) + list.filterIndexed { i, _ -> i < 20 || i % 5 == 0 } + b
        val cols = 8; val w = 310; val h = 270
        val sheet = Bitmap.createBitmap(cols * (w + 6), (pick.size + cols - 1) / cols * (h + 6), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(android.graphics.Color.WHITE)
        pick.forEachIndexed { i, s ->
            val x = i % cols * (w + 6); val y = i / cols * (h + 6)
            c.drawBitmap(s.small, Rect(480, 0, 790, 270), Rect(x, y, x + w, y + h), null)
        }
        (listOf(a, b) + list).forEach { it.small.recycle() }
        File(dir, "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }

    /** Sessions with a note and without, an Up next list, pictures for the Gallery: something for every page to show. */
    protected fun played() {
        val games = Libraries.all.orEmpty().flatMap { it.games }
        val hour = 3_600_000L
        val now = System.currentTimeMillis()
        io.github.zahakj.tandem.data.HomeStore.editSessions { games.take(7).mapIndexed { i, g -> io.github.zahakj.tandem.data.PlaySession(g.key, now - (7 - i) * 11 * hour, 1500L + i * 700) } }
        val last = io.github.zahakj.tandem.data.HomeStore.sessions.last()
        io.github.zahakj.tandem.data.ExtrasStore.updateNotes { it.copy(sessions = mapOf("${last.k}@${last.s}" to "Found the lighthouse key at last. Next time: up the stairs behind the bakery, then the bell."), games = mapOf(last.k to "Playing on the harder setting.")) }
        io.github.zahakj.tandem.data.PlayNextStore.updateList { games.drop(3).take(3).map { g -> io.github.zahakj.tandem.data.UpNextEntry(g.key, added = 1) } }
        val shots = File(android.os.Environment.getExternalStorageDirectory(), "ROMs/screenshots").apply { mkdirs() }
        games.take(6).forEachIndexed { i, g -> File(g.meta.hero!!).copyTo(File(shots, "${g.title}.png"), overwrite = true).setLastModified(1_760_000_000_000L - i * 86_400_000L) }
    }

    /** Pictures are read within the frame that asks for them: what is filmed is the change, not how fast this machine reads. */
    protected fun atOnce() = HomeLayoutsShot().loader(kotlinx.coroutines.Dispatchers.Unconfined)

    protected val bar = listOf("achievements", PlazaUi.ID, "upnext", ShopUi.ID, "gallery", HandbookUi.ID, "journal", io.github.zahakj.tandem.ThisWeek.ID)

    /** Every page opened from the top bar, its button's card on the other screen, and back to it. */
    protected fun fromTheBar(layout: String) {
        val shop = ShopShot()
        try {
            open(layout) { shop.connect(); played(); atOnce() }
            for (id in bar) {
                // The Handbook and This week have no button: opened with another's card showing.
                val button = id.takeIf { it in SystemBar.shownIds() } ?: "journal"
                TopBarFocus.returnTo = button; Nav.focusTick++; settle()
                val card = io.github.zahakj.tandem.Selected.Bar(button)
                org.junit.Assert.assertEquals(card, io.github.zahakj.tandem.Selection.current)
                // The friend tilts its head from side to side, and which way it ends on is chance; so does Pip bob where
                // nothing is earned yet, over the words that say so.
                val head = when (id) { PlazaUi.ID -> Rect(46, 8, 108, 74); "achievements" -> Rect(64, 52, 92, 82); else -> null }
                once("bar-$layout-$id", without = head) {
                    TopBarFocus.returnTo = button
                    if (id == io.github.zahakj.tandem.ThisWeek.ID) Nav.go(Route.Collection(id)) else SystemBar.open(rule.activity, id)
                }
                assertTrue("$id did not open", Nav.route != Route.Home || Places.open)
                once("bar-$layout-$id-back", moves = 0.5, without = head) { if (!closeOwn()) Nav.back() }
                org.junit.Assert.assertEquals(card, io.github.zahakj.tandem.Selection.current)
            }
            done("bar-$layout")
        } finally { shop.over() }
    }
}

/** The homes to Settings and back, and every page from the home. */
class PageTurnShot : PageTurns() {
    @Test fun grid() = home("grid")
    @Test fun gridArabic() = home("grid", "ar")

    /** An icon of the grid has the highlight, not the card above it: icon and ring stay as they were until the home has gone. */
    @Test fun gridTile() = still {
        onIcon()
        // Its last frame too: an icon grows less than a card, and only there had it sunk far enough to be measured.
        change("grid-tile-to-settings", leavesHome = true, stays = 6) { Nav.goNow(Route.Settings) }
        change("grid-tile-back") { Nav.back() }
        assertTrue("not back on the icon", onTile())
        for (at in listOf(1, 3, 5)) { later(); change("grid-tile-twice-$at", then = mapOf(at to { Nav.back() }), leavesHome = true, ticks = true) { Nav.goNow(Route.Settings) } }
        later()
        change("grid-tile-fast", then = mapOf(2 to { Nav.back() }, 4 to { Nav.goNow(Route.Settings) }, 6 to { Nav.back() }), leavesHome = true, ticks = true) { Nav.goNow(Route.Settings) }
        done("grid-tile")
    }

    /** Settings opened in the middle of quick steps, the icon's light card still up: that goes with the home, and turned round it comes back with it and makes way for the details, once. */
    @Test fun gridTilePassing() = still {
        onIcon()
        for (at in listOf(3, 5)) {
            later()
            press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(80))
            press(android.view.KeyEvent.KEYCODE_DPAD_LEFT)
            repeat(6) { rule.mainClock.advanceTimeByFrame() }
            assertTrue("nothing is passed by", io.github.zahakj.tandem.Selection.passing != null)
            once("grid-tile-passing-$at", at = mapOf(at to { Nav.back() }), round = true) { Nav.goNow(Route.Settings) }
        }
        done("grid-tile-passing")
    }

    /** Every page turned round halfway, on its way in and on its way out: the other screen never shows anything but what it had. */
    @Test fun turnedRound() = still {
        open("grid")
        val pages = listOf("settings" to Route.Settings, "system" to Route.System("snes"), "collection" to Route.Collection("fav"), "genres" to Route.Genres, "widgets" to Route.Widgets, "gallery" to Route.Tool("gallery"), "system-app" to Route.Tool(SystemUi.ID), "handbook" to HandbookUi.route)
        for ((n, r) in pages) {
            visit(r); later()
            change("round-$n", then = mapOf(3 to { Nav.back() }), keeps = true, ticks = true) { Nav.goNow(r) }
            Nav.goNow(r); settle(); later()
            change("round-$n-back", then = mapOf(3 to { Nav.goNow(r) }), keeps = true, ticks = true) { Nav.back() }
            Nav.back(); settle()
        }
        // The friends there sway, so only what the home had is looked at.
        for ((n, r) in listOf("plaza" to Route.Tool(PlazaUi.ID), "me" to Route.Tool(MeEditor.ROUTE_ID))) {
            visit(r); later()
            change("round-$n", then = mapOf(3 to { Nav.back() }), keeps = true, ticks = true) { Nav.goNow(r) }
        }
        done("turned-round")
    }

    /** A page that stands in for the home in Make it yours says no buttons of its own: the Studio has that screen, with nothing over it. */
    @Test fun standInSaysNoButtons() {
        val was = Store.settings.bottomMode
        try {
            open("carousel") { Store.updateSettings { it.copy(bottomMode = "clock") } }
            Studio.show(knob = "Games view"); settle(3000)
            assertTrue("no page stands in: ${Studio.row()?.en}", StudioPlace.page() != null)
            assertTrue("its buttons are said over the Studio's", KeyHints.row == null)
            done("stand-in")
        } finally { Store.updateSettings { it.copy(bottomMode = was) } }
    }

    /** With nothing floating: what sways by itself is not where it was a few frames before, and counted as gone. */
    private fun still(run: () -> Unit) {
        val was = io.github.zahakj.tandem.data.ExtrasStore.settings.floating
        io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(floating = false) }
        try { run() } finally { io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(floating = was) } }
    }

    /** Long enough after the last press that nothing waits for it any more. */
    private fun later() { settle(300); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000)); settle(600) }

    private fun press(code: Int) = rule.runOnUiThread {
        val now = android.os.SystemClock.uptimeMillis()
        for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
            rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, action, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
    }

    private fun onTile() = !HomeExtras.cardFocused && io.github.zahakj.tandem.Selection.current.let { it is io.github.zahakj.tandem.Selected.System || it is io.github.zahakj.tandem.Selected.GameItem }

    /** The grid with the highlight on a system's icon, at rest. */
    private fun onIcon() {
        open("grid"); visit(Route.Settings)
        repeat(3) { if (!onTile()) { press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT); settle(3000) } }
        later()
        assertTrue("no icon highlighted: ${io.github.zahakj.tandem.Selection.current}", onTile())
        assertTrue("its details aren't up yet", io.github.zahakj.tandem.Selection.passing == null)
    }

    @Test fun carousel() = home("carousel")
    @Test fun console() = home("console")
    @Test fun prism() = home("prism")
    @Test fun stage() = home("stage")
    @Test fun spotlight() = home("spotlight")
    @Test fun orbit() = home("orbit")
    @Test fun list() = home("list")
    @Test fun shelves() = home("shelves")
    @Test fun consoleArabic() = home("console", "ar")

    /** With one screen the home says its buttons at its own foot, and takes them along. */
    private fun alone(layout: String) = try {
        open(layout) { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = true) } }
        visit(Route.Settings)
        change("one-$layout-to-settings", strict = false, leavesHome = true) { Nav.goNow(Route.Settings) }
        change("one-$layout-back", strict = false) { Nav.back() }
        change("one-$layout-twice", strict = false, then = mapOf(3 to { Nav.back() }), leavesHome = true) { Nav.goNow(Route.Settings) }
        done("one-$layout")
    } finally { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } }

    /** From the dock, one of whose icons has the highlight: Open stays until the home has gone, and never turns into the home's own Play. */
    private fun aloneFromTheDock(layout: String) = try {
        open(layout) { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = true) } }
        visit(HandbookUi.route)
        fun app() = io.github.zahakj.tandem.Selection.current is io.github.zahakj.tandem.Selected.App
        for (i in 1..5) if (!app()) {
            rule.runOnUiThread {
                val now = android.os.SystemClock.uptimeMillis()
                for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
                    rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, action, android.view.KeyEvent.KEYCODE_DPAD_DOWN, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
            }
            settle(3000)
        }
        assertTrue("never came to the dock: ${io.github.zahakj.tandem.Selection.current}", app())
        val play = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.screens_hint_play)
        val says = saidOnTop()
        assertTrue("the dock's own: $says", io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.screens_hint_open) in says && play !in says)
        // The page that opens says its own already, unseen: only the home's Play is looked for.
        change("one-$layout-dock-to-handbook", strict = false, then = (0 until 18).associateWith { i -> { if (PageAlong.turn?.front == Route.Home && play in saidOnTop()) wrong += "$layout frame $i: the home says $play as it leaves" } }) { Nav.goNow(HandbookUi.route) }
        change("one-$layout-dock-back", strict = false) { Nav.back() }
        done("one-$layout-dock")
    } finally { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } }

    @Test fun oneScreenDockStage() = aloneFromTheDock("stage")
    @Test fun oneScreenDockCarousel() = aloneFromTheDock("carousel")

    @Test fun oneScreenGrid() = alone("grid")
    @Test fun oneScreenStage() = alone("stage")
    @Test fun oneScreenShelves() = alone("shelves")
    @Test fun oneScreenCarousel() = alone("carousel")
    @Test fun oneScreenSpotlight() = alone("spotlight")

    /** A game still running: the home says Close for it, and takes that along too. */
    @Test fun stageRunning() {
        val f = io.github.zahakj.tandem.RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val running = f.get(io.github.zahakj.tandem.RunningGames) as androidx.compose.runtime.MutableState<List<io.github.zahakj.tandem.RunningGame>>
        fun made() {
            running.value = Libraries.all.orEmpty().flatMap { it.games }.sortedByDescending { it.meta.lastPlayed }.take(2)
                .mapIndexed { i, g -> io.github.zahakj.tandem.RunningGame("one.player$i", "Player", g, System.currentTimeMillis() - 600_000) }
        }
        try {
            open("stage")
            visit(Route.Settings)
            // The real look at what runs, every twelve seconds, finds no such app: made up again right after one, they stay till the next.
            made()
            for (i in 1..20) if (running.value.isNotEmpty()) settle(1000)
            assertTrue("nothing looked at what runs", running.value.isEmpty())
            made(); settle()
            val close = io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.common_close)
            assertTrue("Close isn't said: ${saidOnTop()} ${saidBelow()}", (saidOnTop() + saidBelow()).any { close in it })
            // Once, before that next look. Settings has its own lower page about the game later than others.
            change("stage-running-to-settings", strict = false, leavesHome = true) { Nav.goNow(Route.Settings) }
            assertTrue("the running game was gone before the home was", running.value.isNotEmpty())
            done("stage-running")
        } finally { running.value = emptyList() }
    }

    /** Every page there is, from the home or from Settings, and back. */
    @Test fun pages() {
        open("carousel")
        val pages = listOf(
            "system" to Route.System("snes"), "collection" to Route.Collection("fav"), "genres" to Route.Genres,
            "widgets" to Route.Widgets, "gallery" to Route.Tool("gallery"), "plaza" to Route.Tool("plaza"),
            "system-app" to Route.Tool(SystemUi.ID),
            "handbook" to HandbookUi.route,
        )
        for ((n, r) in pages) { visit(r); change("page-$n") { Nav.goNow(r) }; change("page-$n-back") { Nav.back() } }
        done("pages")
    }

    /** The Gallery with pictures in it and the Handbook, from the icon grid: the other screen goes from one to the other. */
    @Test fun galleryAndHandbook() {
        val shots = File(android.os.Environment.getExternalStorageDirectory(), "ROMs/screenshots").apply { mkdirs() }
        open("grid") {
            Libraries.all.orEmpty().take(3).flatMap { it.games.take(3) }.forEachIndexed { i, g ->
                val from = File(g.meta.hero!!)
                from.copyTo(File(shots, "${g.title}.png"), overwrite = true).setLastModified(1_760_000_000_000L - i * 86_400_000L)
            }
        }
        for ((n, r) in listOf("gallery" to Route.Tool("gallery"), "handbook" to HandbookUi.route)) {
            // The first time nothing is known: neither the pictures nor where it opens.
            change("$n-first", strict = false) { Nav.goNow(r) }
            assertTrue("$n: no pictures", n != "gallery" || GalleryUi.shots?.isNotEmpty() == true)
            Nav.back(); settle()
            change("$n-grid", only = listOf("bottom")) { Nav.goNow(r) }
            change("$n-grid-back", only = listOf("bottom")) { Nav.back() }
        }
        done("gallery-handbook")
    }

    /** Make it yours, from Settings and back to it, and from the home. */
    @Test fun studio() {
        open("grid")
        Nav.goNow(Route.Settings); settle()
        Studio.show(); settle(); Studio.close(); settle()
        Nav.goNow(Route.Settings); settle()
        change("studio-from-settings", strict = false) { Studio.show() }
        change("studio-close", strict = false) { Studio.close() }
        // The same with a part being picked, where the home also steps back.
        Nav.goNow(Route.Settings); settle()
        change("studio-picking-from-settings", strict = false) { Studio.show(spot = "dock") }
        change("studio-picking-close", strict = false) { Studio.close() }
        // Left without saving a change: from the question straight to the home, on both screens.
        Studio.show(); settle()
        Store.updateSettings { it.copy(look = it.look.copy(gridScroll = if (it.look.gridScroll == "vertical") "paged" else "vertical")) }
        settle(600)
        Studio.close(); settle()
        change("studio-dont-save", frames = 24, strict = false) { Studio.leaveWith(1) }
        done("studio")
    }

    /** The Shop, with a PC's games in it: opened and left from the home and from Settings, and its downloads. */
    @Test fun shop() {
        val shop = ShopShot()
        try {
            open("grid") { shop.connect() }
            for ((n, r) in listOf("shop" to ShopUi.route, "shop-settings" to Route.SettingsPage(ShopUi.SETTINGS))) {
                visit(r); change(n) { Nav.goNow(r) }; change("$n-back") { Nav.back() }
            }
            Nav.goNow(ShopUi.route); settle()
            val downloads = Route.Tool(ShopUi.DOWNLOADS)
            visit(downloads); change("shop-downloads") { Nav.goNow(downloads) }; change("shop-downloads-back") { Nav.back() }
            done("shop")
        } finally { shop.over() }
    }
}

/** Every page from the top bar of the icon grid. */
class GridBarPageTurnShot : PageTurns() {
    @Test fun barPagesGrid() = fromTheBar("grid")
}

/** Every page from the top bar of the Console home. */
class ConsoleBarPageTurnShot : PageTurns() {
    @Test fun barPagesConsole() = fromTheBar("console")
}

/** What opens over a page, and Play next, the Journal, Achievements and Stats. */
class PopupPageTurnShot : PageTurns() {
    /** Folders in a popup, as a page and over the whole screen; Start, search, the keyboard, a game's menu. */
    @Test fun panels() {
        open("grid")
        val r = Route.System("snes")
        // One that fills the screen changes places with it like a page; a small one opens over it.
        fun over(name: String, strict: Boolean = true, only: List<String> = emptyList(), shut: () -> Unit, go: () -> Unit) {
            go(); settle(); shut(); settle()
            change(name, strict = strict, only = only, together = false, go = go); change("$name-back", strict = strict, only = only, together = false, go = shut)
        }
        val g = Libraries.all.orEmpty().first().games.first()
        for (how in listOf("popup", "fullscreen")) {
            Store.updateSettings { it.copy(look = it.look.copy(gridFolders = how)) }; settle()
            over("folder-$how", shut = { FolderPopup.close() }) { FolderPopup.open(r) }
            if (how == "popup") {
                FolderPopup.open(r); settle()
                over("edit-in-folder", only = listOf("top"), shut = { GameEditor.close() }) { GameEditor.edit(g) }
                FolderPopup.close(); settle()
            }
        }
        over("edit", only = listOf("top"), shut = { GameEditor.close() }) { GameEditor.edit(g) }
        over("start", strict = false, shut = { StartMenu.close() }) { StartMenu.show() }
        over("search", shut = { Nav.closeOverlays() }) { Nav.search = true }
        over("keyboard", strict = false, shut = { TextEntry.request = null; Nav.focusTick++ }) { TextEntry.ask({ "Name" }) {} }
        over("game", strict = false, shut = { Nav.closeMenus() }) { Nav.openMenu(g) }
        Nav.goNow(Route.Settings); settle()
        over("settings-search", shut = { SettingsSearch.close() }) { SettingsSearch.show() }
        done("panels")
    }

    /**
     * Play next, the Journal, Achievements and Stats: each opened over the home and closed again, then along the strip with
     * L1 and R1 as far as the Journal, where they change the month. In every frame only the page left and the page opened show, never both and never neither.
     */
    @Test fun places() {
        open("grid") { played(); atOnce() }
        class Place(val name: String, val show: () -> Unit, val back: () -> Unit, val button: (Button) -> Boolean, val isOpen: () -> Boolean)
        val four = listOf(
            Place("play-next", { PlayNextUi.show() }, { PlayNextUi.back() }, { PlayNextUi.onButton(it) }, { PlayNextUi.showing }),
            Place("journal", { JournalUi.show() }, { JournalUi.back() }, { JournalUi.onButton(it) }, { JournalUi.showing }),
            Place("achievements", { AchievementsUi.show() }, { AchievementsUi.back() }, { AchievementsUi.onButton(it) }, { AchievementsUi.showing }),
        )
        val both = listOf("top", "bottom")
        // Once each first: what is filmed is the change, not the first gathering.
        for (p in four) { p.show(); settle(2500); Places.closeAll(); settle() }
        for (p in four) {
            change("place-${p.name}", only = both) { p.show() }
            assertTrue("${p.name} did not open", p.isOpen())
            change("place-${p.name}-back", only = both) { p.back() }
            assertTrue("${p.name} did not close", !Places.open)
        }
        // Along the strip to the Journal and Achievements, where L1 and R1 change the span and the list.
        for ((at, step) in listOf(0 to 1, 0 to -1)) {
            four[at].show(); settle(2500)
            val to = (at + step + 3) % 3
            change("place-${four[at].name}-${if (step > 0) "r1" else "l1"}", only = both) { four[at].button(if (step > 0) Button.R1 else Button.L1) }
            assertTrue("${four[to].name} is not the one open", four.indices.all { four[it].isOpen() == (it == to) })
            Places.closeAll(); settle()
        }
        Places.closeAll(); settle()
        done("places")
    }

    /** The Home button leaves them for the grid, as it leaves any other page. */
    @Test fun homeButtonClosesPages() {
        open("grid")
        val pages = listOf("Play next" to { PlayNextUi.show() }, "Journal" to { JournalUi.show() }, "Achievements" to { AchievementsUi.show() })
        for ((name, show) in pages) {
            show(); settle()
            assertTrue("$name did not open", Places.open)
            Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)); settle()
            assertTrue("$name is still open", !Places.open && Nav.route == Route.Home)
        }
    }

    /** B closes a popup and is let go while the highlight is still on its way back: that is no new press. */
    @Test fun lettingGoIsNoPress() {
        fun key(action: Int) = io.github.zahakj.tandem.Chords.wakeScreensaver(android.view.KeyEvent(action, android.view.KeyEvent.KEYCODE_BUTTON_B))
        val popup = Any()
        Layers.push(popup); key(android.view.KeyEvent.ACTION_DOWN)
        assertTrue("a press is new", !Layers.handedBack)
        Layers.pop(popup); key(android.view.KeyEvent.ACTION_UP)
        assertTrue("letting go counted as a press", Layers.handedBack)
        key(android.view.KeyEvent.ACTION_DOWN)
        assertTrue(!Layers.handedBack)
    }

    /** A folder closed while it still opens: its first game, highlighted late, isn't what the home says (its name stood over the tile's). */
    @Test fun folderClosedEarly() {
        open("grid")
        val tile = io.github.zahakj.tandem.Selected.System(Libraries.all.orEmpty().first { it.platform.id == "gba" })
        val late = ArrayList<String>()
        for (n in 1..14) {
            io.github.zahakj.tandem.Selection.current = tile
            FolderPopup.open(Route.System("gba"))
            Snapshot.sendApplyNotifications()
            repeat(n) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            FolderPopup.back()
            Snapshot.sendApplyNotifications()
            for (f in 0 until 12) {
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                // The home's own highlight is back on the tile the test never left: only a game of the folder is wrong.
                val s = io.github.zahakj.tandem.Selection.current
                if (s is io.github.zahakj.tandem.Selected.GameItem && s.game.platform.id == "gba" && s.game in tile.library.games) late += "closed after $n, frame $f: ${s.game.title}"
            }
            settle()
        }
        assertTrue(late.joinToString("\n"), late.isEmpty())
    }

    /** A folder opens: until its first item is highlighted the other screen shows the page's own item, with that one's buttons. */
    @Test fun folderKeepsThePagesButtons() {
        open("grid")
        val tile = io.github.zahakj.tandem.Selected.System(Libraries.all.orEmpty().first { it.platform.id == "gba" })
        io.github.zahakj.tandem.Selection.current = tile
        settle(3000)
        val own = saidBelow()
        assertTrue("no buttons below", own.isNotEmpty())
        val seen = ArrayList<Set<String>>()
        FolderPopup.open(Route.System("gba"))
        Snapshot.sendApplyNotifications()
        var frames = 0
        for (f in 0 until 60) {
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            if (io.github.zahakj.tandem.Selection.current == tile) frames++
            seen += saidBelow()
        }
        assertTrue("the folder spoke at once", frames > 0)
        settle(3000)
        val game = saidBelow()
        assertTrue("B isn't said in the folder: $game", game != own)
        // The tile's row, then the first game's: never one with buttons of both.
        val changed = seen.mapIndexedNotNull { f, s -> if (s == own || s == game) null else "frame $f: $s, neither $own nor $game" }
        FolderPopup.back(); settle(3000)
        assertTrue(changed.joinToString("\n"), changed.isEmpty())
    }

    /**
     * Down to the dock and up again: the row below is the game's or the app's in every frame, or both as one goes and the
     * other comes. The game's got an A as it left, and everything over it jumped up.
     */
    private fun dock(layout: String) {
        open(layout)
        fun app() = io.github.zahakj.tandem.Selection.current is io.github.zahakj.tandem.Selected.App
        fun press(code: Int, name: String) {
            val was = saidBelow()
            rule.runOnUiThread {
                val now = android.os.SystemClock.uptimeMillis()
                for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
                    rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, action, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
            }
            Snapshot.sendApplyNotifications()
            val seen = ArrayList<Set<String>>()
            repeat(40) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); seen += saidBelow() }
            settle(3000)
            val now = saidBelow()
            log.append("$name: $was -> $now\n")
            seen.forEachIndexed { i, s -> if (s != was && s != now && s != was + now) wrong += "$name frame $i: $s, neither $was nor $now" }
        }
        // Some homes highlight nothing before the first key.
        fun row() = !app() && io.github.zahakj.tandem.Selection.current != io.github.zahakj.tandem.Selected.Home
        for (i in 1..3) if (!row()) press(if (app()) android.view.KeyEvent.KEYCODE_DPAD_UP else android.view.KeyEvent.KEYCODE_DPAD_RIGHT, "$layout first $i")
        wrong.clear()
        assertTrue("nothing highlighted: ${io.github.zahakj.tandem.Selection.current}", row())
        for (i in 1..4) if (!app()) press(android.view.KeyEvent.KEYCODE_DPAD_DOWN, "$layout down $i")
        assertTrue("never came to the dock: ${io.github.zahakj.tandem.Selection.current}", app())
        for (i in 1..2) if (app()) press(android.view.KeyEvent.KEYCODE_DPAD_UP, "$layout up $i")
        assertTrue("never came back up", !app())
        done("dock-$layout")
    }

    @Test fun dockStage() = dock("stage")
    @Test fun dockCarousel() = dock("carousel")

    /** A folder and search closed: the other screen has the page's own again as soon as the popup has gone. */
    @Test fun popupsClose() {
        open("grid")
        // Another game than the folder's first: a highlight of the page's own, as its focused tile leaves it.
        val under = io.github.zahakj.tandem.Selection.current
        val first = Libraries.all.orEmpty().first { it.platform.id == "snes" }.games
        FolderPopup.open(Route.System("snes")); settle(3000)
        assertTrue("the folder highlights nothing", io.github.zahakj.tandem.Selection.current is io.github.zahakj.tandem.Selected.GameItem)
        first.firstOrNull { io.github.zahakj.tandem.Selected.GameItem(it) != under }?.let { io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(it) }
        settle(3000)
        once("folder-close", moves = 0.5, by = 14) { FolderPopup.back() }
        val home = io.github.zahakj.tandem.Selection.current
        Nav.search = true; settle(); SearchState.query = "ma"; settle(3000)
        assertTrue("search highlights nothing", io.github.zahakj.tandem.Selection.current is io.github.zahakj.tandem.Selected.GameItem)
        once("search-close", moves = 0.5, by = 14) { Nav.closeOverlays() }
        org.junit.Assert.assertEquals(home, io.github.zahakj.tandem.Selection.current)
        SearchState.query = ""
        done("popups")
    }

    /** One list in Start gives way to another, and to search: never two to read at once. */
    @Test fun startLists() {
        open("grid")
        StartMenu.show(); settle(3000)
        // The panel both lists lie on counts for some more in each. The last rows are still coming at the 18th frame.
        change("start-tools", frames = 24, together = false, shared = 0.4) { StartMenu.page = "tools" }
        change("start-tools-back", frames = 24, together = false, shared = 0.4) { StartMenu.page = null }
        // Search brings its own panel before its words: that is what shows for a frame longer.
        change("start-search", together = false, dark = 4) { StartMenu.go { Nav.search = true } }
        Nav.closeOverlays()
        done("start")
    }

    /** B from a tool opened in Start › Tools: what stands beside the panel waits until the tool has gone. */
    @Test fun toolBackToStart() {
        open("grid")
        fun tool() { StartMenu.show(); StartMenu.page = "tools"; settle(); StartMenu.goTool("shop") { Nav.goNow(ShopUi.route) }; settle() }
        tool(); Nav.back(); settle()
        assertTrue(StartMenu.open)
        StartMenu.close(); settle(); tool()
        change("tool-back") { Nav.back() }
        assertTrue(StartMenu.open)
        done("tool-back")
    }

    /** The keyboard names what it searches in the language picked. */
    @Test fun searchTitleIsTranslated() {
        val titles = LinkedHashMap<String, String?>()
        open("grid")
        Nav.goNow(Route.Systems); settle()
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag); settle()
            io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.X); settle()
            titles[tag] = TextEntry.request?.title?.invoke()
            TextEntry.request = null; Nav.focusTick++; settle()
        }
        Lang.choose("en")
        assertTrue("$titles", titles.values.none { it == null } && titles.values.toSet().size == titles.size)
    }
}

/** The pages of Settings, and how a single page comes. */
class SettingsPageTurnShot : PageTurns() {
    @Test fun settingsPages() {
        open("carousel")
        Nav.goNow(Route.Settings); settle()
        val pages = SettingsCategories.ids.map { it to SettingsCategories.route(it) } +
            listOf("themepacks" to Route.ThemePacks, "getlook" to Route.GetLook, "sharelook" to Route.ShareLook, "gamefolders" to Route.GameFolders, "systems" to Route.Systems, "rebind" to Route.Rebind, "scrape" to Route.Scrape)
        for ((n, r) in pages) { visit(r); change("settings-$n") { Nav.goNow(r) }; change("settings-$n-back") { Nav.back() } }
        // L1 and R1: from one page to the next.
        Nav.goNow(pages[0].second); settle()
        change("settings-r1") { Nav.replace(pages[1].second, 1) }
        change("settings-l1") { Nav.replace(pages[0].second, -1) }
        done("settings-pages")
    }

    /** A page with nothing to highlight until its content comes, late; and one with nothing at all. */
    @Test fun lateContent() {
        val shop = ShopShot()
        try {
            open("grid") { shop.connect(); played(); atOnce() }
            fun card() { TopBarFocus.returnTo = "journal"; Nav.focusTick++; settle() }
            card()
            // The Shop sorts its lists off the main thread: every thread there is busy until frame 45.
            val free = java.util.concurrent.CountDownLatch(1)
            val busy = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
            once("late", frames = 110, at = mapOf(45 to { free.countDown(); Thread.sleep(400); org.robolectric.shadows.ShadowLooper.idleMainLooper() })) {
                repeat(256) { busy.launch { free.await() } }
                Nav.goNow(ShopUi.route)
            }
            Nav.back(); card()
            once("nothing", frames = 160) { Nav.goNow(Route.Tool("gone")) }
            // Left before it said anything: nothing leaves, and the home's comes with it.
            Nav.back(); card()
            Nav.goNow(Route.Tool("gone")); repeat(40) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame() }
            once("nothing-back", moves = 0.5) { Nav.back() }
            card()
            Nav.goNow(Route.Tool("gone")); settle(3000)
            val now = io.github.zahakj.tandem.Selection.current
            if (now != io.github.zahakj.tandem.Selected.Home) wrong += "nothing: still on ${now::class.simpleName}, focus in ${FocusMemory.get(Nav.route.key)}"
            done("late")
        } finally { shop.over() }
    }

    /** A folder of the icon grid, first opened: a cover that is there stays there. And Read more works in it. */
    @Test fun coversStay() {
        open("grid")
        val games = Libraries.all.orEmpty().first { it.platform.id == "snes" }.games
        val id = io.github.zahakj.tandem.data.IconGridStore.createFolder("Games", games.map { "game:${it.key}" }, null, io.github.zahakj.tandem.data.GridShown(emptyList(), emptySet(), 4), 0)
        settle()
        IconGrid.openFolder = id; settle()
        val whole = Frame(shot()).of("top")
        IconGrid.openFolder = null; settle()
        val empty = Frame(shot()).of("top")
        for (round in 1..3) {
            cold()
            IconGrid.openFolder = id
            Snapshot.sendApplyNotifications()
            var best = 0.0
            val seen = ArrayList<Double>()
            repeat(60) { i ->
                rule.mainClock.advanceTimeByFrame(); Thread.sleep(6)
                val now = parts(Frame(shot()).of("top"), empty, whole)?.second ?: return@repeat
                seen += now
                if (now < best - 0.12) wrong += "covers $round frame $i: from %.2f to %.2f".format(best, now)
                best = maxOf(best, now)
            }
            log.append("covers $round: ").append(seen.joinToString(" ") { "%.2f".format(it) }).append('\n')
            if (best < 0.8) wrong += "covers $round: never whole (%.2f)".format(best)
            settle(); IconGrid.openFolder = null; settle()
        }
        IconGrid.openFolder = id; settle()
        io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(games.first { !it.meta.description.isNullOrBlank() })
        io.github.zahakj.tandem.Buttons.press(io.github.zahakj.tandem.Button.Story); settle()
        if (StoryReader.game == null) wrong += "Read more did nothing in a folder"
        StoryReader.close(); IconGrid.openFolder = null; settle()
        done("covers")
    }

    /** The other screen: from one highlighted thing to the next. */
    @Test fun details() {
        open("console")
        val games = Libraries.all.orEmpty().first().games
        fun on(s: io.github.zahakj.tandem.Selected) { io.github.zahakj.tandem.Selection.current = s }
        on(io.github.zahakj.tandem.Selected.GameItem(games[0])); settle(2500)
        on(io.github.zahakj.tandem.Selected.GameItem(games[1])); settle(2500)
        change("details-game", strict = false) { on(io.github.zahakj.tandem.Selected.GameItem(games[0])) }
        change("details-system", strict = false) { on(io.github.zahakj.tandem.Selected.System(Libraries.all.orEmpty()[1])) }
        done("details")
    }

    /**
     * The change by itself, with a red page and a blue one that fill the screen on black: in every frame the whole
     * screen is one colour (an edge of a page inside it would show black), only one page shows, and one always does.
     */
    @Config(sdk = [34], qualifiers = "w160dp-h90dp-land-mdpi")
    @Test fun onlyOnePageAndNoEdge() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        lateinit var turn: PageTurn
        var on by androidx.compose.runtime.mutableStateOf<Route>(Route.Home)
        var side = 1f
        rule.setContent {
            turn = androidx.compose.runtime.remember { PageTurn(Route.Home) }
            androidx.compose.runtime.LaunchedEffect(on) { turn.turn(on, side, back = on == Route.Home) }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                for ((r, c) in listOf(Route.Home to Color.Red, Route.Settings to Color.Blue, Route.Widgets to Color.Green)) Box(Modifier.fillMaxSize().then(turn.layer(r)).background(c))
            }
        }
        fun check(what: String) {
            val b = shot()
            val px = intArrayOf(b.getPixel(0, 0), b.getPixel(b.width - 1, 0), b.getPixel(0, b.height - 1), b.getPixel(b.width - 1, b.height - 1), b.getPixel(b.width / 2, b.height / 2))
            b.recycle()
            if (px.toSet().size > 1) wrong += "$what: an edge shows (${px.joinToString { Integer.toHexString(it) }})"
            val shown = listOf(px[0] shr 16 and 255, px[0] shr 8 and 255, px[0] and 255)
            if (shown.count { it > 0 } > 1) wrong += "$what: two pages $shown"
            if (shown.max() < 25) wrong += "$what: nothing shows $shown"
        }
        val live = Themes::class.java.declaredFields.first { it.name == "live\$delegate" }.apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val theme = live.get(Themes) as androidx.compose.runtime.MutableState<ThemeSpec>
        settle(600)
        // From a side, then out of an item near a corner and back into it.
        for (item in listOf(null, androidx.compose.ui.geometry.Offset(0.1f, 0.85f))) for (style in AnimationStyle.entries) for ((intensity, reduce, from) in listOf(Triple(0, false, 1f), Triple(1, true, -1f), Triple(2, false, -1f))) {
            theme.value = theme.value.copy(animation = style)
            io.github.zahakj.tandem.data.ExtrasStore.update { it.copy(intensity = intensity) }
            Store.updateSettings { it.copy(reduceMotion = reduce) }
            side = from
            for (r in listOf(Route.Settings, Route.Widgets)) PageFrom.set(r, item)
            val name = "${if (item == null) "" else "from an item "}$style $intensity ${if (reduce) "reduced" else ""} $from"
            // There, and back; then there with B after 2 to 7 frames, and a third page before that has come back.
            for (stop in listOf(0, 2, 5, 7)) {
                on = Route.Settings; Snapshot.sendApplyNotifications()
                repeat(if (stop == 0) 16 else stop) { rule.mainClock.advanceTimeByFrame(); check("$name there $stop/$it") }
                if (stop == 0 && turn.fade < 1f) wrong += "$name: not done after 16 frames"
                on = if (stop % 2 == 1) Route.Widgets else Route.Home; Snapshot.sendApplyNotifications()
                repeat(4) { rule.mainClock.advanceTimeByFrame(); check("$name on $stop/$it") }
                on = Route.Home; Snapshot.sendApplyNotifications()
                repeat(16) { rule.mainClock.advanceTimeByFrame(); check("$name back $stop/$it") }
                if (turn.front != Route.Home || turn.fade < 1f) wrong += "$name: not back"
            }
        }
        done("alone")
    }

    /** A page is built once: the one coming is the same one when it is in front, from a kept page or from another. */
    @Test fun aPageIsBuiltOnce() {
        rule.mainClock.autoAdvance = false
        val turn = PageTurn(Route.Home)
        var on by androidx.compose.runtime.mutableStateOf<Route>(Route.Home)
        val built = ArrayList<Route>()
        rule.setContent {
            androidx.compose.runtime.LaunchedEffect(on) { turn.turn(on, 1f) }
            TurningPages(turn, on, setOf(Route.Home)) { r -> androidx.compose.runtime.remember { built += r } }
        }
        for (r in listOf(Route.Widgets, Route.Genres, Route.Home)) { on = r; settle(600) }
        org.junit.Assert.assertEquals(listOf<Route>(Route.Widgets, Route.Genres), built)
    }
}
