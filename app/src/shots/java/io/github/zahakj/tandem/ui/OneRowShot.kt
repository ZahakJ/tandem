package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * The icon grid with one row (OneRow.kt) in Tandem itself, both screens side by side at their own size: pictures of
 * each preset in English and Arabic in `onerow/`, and what the row does a frame at a time: the ring stays in its place
 * while the row slides under it, tiles end where they are drawn, and a step composes only what changed. Only with
 * `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class OneRowShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "onerow").apply { mkdirs() } }
    private val home = Route.Home.key

    private fun frame() {
        rule.mainClock.advanceTimeByFrame()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        rule.waitForIdle()
    }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    private fun picture(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    // The activity is asked for once, before: asking runs everything waiting, the next frames too.
    private fun press(code: Int) { val on = rule.activity; rule.runOnUiThread { tap(on, code) } }

    private fun tap(on: ComponentActivity, code: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            on.dispatchKeyEvent(KeyEvent(now, now, action, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
    }

    /** Something in place of both screens. */
    private val shown = androidx.compose.runtime.mutableStateOf<(@androidx.compose.runtime.Composable () -> Unit)?>(null)

    private fun open(lang: String, row: OneRow?, rows: Int = 1, swap: Boolean = false, on: String? = "s:snes", font: Float = 1f, wide: Int = 1920) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridRows = rows, oneRow = row, swapScreens = swap)) }
        // A message from a test before would stand over the strip's end: there is no one here to put it away.
        Toasts.message = null
        if (RowOffer.open) RowOffer.close(take = false)
        val won = Libraries.all.orEmpty().first { it.platform.id == "snes" }.games.first()
        val games = Libraries.all.orEmpty().flatMap { it.games }.take(4) + won
        Store.update(won.key) { it.copy(raId = 1, status = "playing") }
        io.github.zahakj.tandem.data.HomeStore.updateRa { it.copy(user = "someone", key = "none", enabled = true) }
        if (on == "long") Store.update(games[1].key) { it.copy(title = LONG) }
        // The first one has everything: screenshots, a status, a rating. The second has its key art alone.
        val drawn = HomeLayoutsShot()
        val shots = listOf(0xFF2B6CB0, 0xFFB7791F, 0xFF97266D).mapIndexed { i, c -> drawn.picture("row-shot-$i", 1280, 720, c.toInt(), 0xFF1A202C.toInt(), null) }
        Store.update(games[0].key) { it.copy(screenshot = shots[0], titleScreen = shots[1], status = "playing", description = it.description ?: STORY) }
        io.github.zahakj.tandem.data.OwnStore.rate(games[0].key, 9)
        IconGridStore.update { c -> c.copy(added = c.added + games.map { "game:${it.key}" }, styles = logo?.let { c.styles + ("s:snes" to it) } ?: (c.styles - "s:snes")) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.forget(home)
        if (on != null) FocusMemory.remember(home, if (on == "game") "game:${games[0].key}" else if (on == "plain" || on == "long") "game:${games[1].key}" else if (on == "won") "game:${won.key}" else on)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, font), LocalLibraryGuest provides true) {
                shown.value?.let { TandemTheme { it() } } ?: Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { wide.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { if (swap) BottomContent() else Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swap) Main(1) else BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun shoot(name: String, lang: String, row: OneRow?, on: String? = "s:snes", swap: Boolean = false) { open(lang, row, swap = swap, on = on); picture(name) }

    // ---- What stands above and below ----

    /** The arrangements by name: each place on its own. */
    private val arrangements = linkedMapOf(
        "marquee" to OneRow.MARQUEE, "panorama" to OneRow.PANORAMA,
        "name-and-games-above" to OneRow(above = "inside", under = "none", nameAt = "above"),
        "banner-below" to OneRow(under = "banner"),
        "banner-above-games-below" to OneRow(above = "banner"),
        "facts-above-banner-below" to OneRow(above = "facts", under = "banner", nameAt = "above"),
        "name-alone-above" to OneRow(under = "none", nameAt = "above"),
        "icons-alone" to OneRow(under = "none", name = "none", facts = false),
        "start-marquee" to OneRow.MARQUEE.copy(place = "start"),
        "large-both" to OneRow(size = "l", covers = "l", above = "banner"),
    )

    private fun look(row: OneRow) { rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(oneRow = row)) } } }

    private fun all(prefix: String) { for ((n, r) in arrangements) { look(r); settle(1500); nothingTouches("$prefix $n", r); picture("parts-$prefix-$n") } }

    /** What is drawn stands clear of the strip on top, the row's ring and the dock, as the plan says for the room there is. */
    private fun nothingTouches(what: String, r: OneRow) {
        val (w, h) = IconGrid.rowRoom!!
        val p = RowPlan.of(w, h, r)
        val d = 369f / 160f
        val ring = ring()
        // The grid's own coordinates: as high as the row, with the room a lifted tile has.
        assertEquals("$what: the ring is on the chosen icon", p.chosen.value * d, ring.height, 2f)
        if (p.aboveH > 0.dp) assertTrue("$what: ${p.aboveTop} clear of the strip", p.aboveTop >= RowPlan.CLEAR - 0.1.dp)
        assertTrue("$what: the ring has its room", p.pad >= p.room)
        val foot = p.textTop + (if (p.nameAbove) 0.dp else p.name + p.facts) + (if (p.under > 0.dp) p.under + RowPlan.SPACE else 0.dp)
        assertTrue("$what: $foot of $h", foot <= h + 0.5.dp)
    }

    @Test fun parts() { open("en", OneRow.SHOWCASE); all("en") }
    @Test fun partsArabic() { open("ar", OneRow.SHOWCASE); all("ar") }
    @Test fun partsOnAGame() { open("en", OneRow.SHOWCASE, on = "game"); all("game") }
    @Test fun partsOnAPlainGame() { open("en", OneRow.SHOWCASE, on = "plain"); all("plain") }
    @Test fun partsSwapped() { open("en", OneRow.SHOWCASE, swap = true); all("swapped") }
    @Test fun partsLargeText() { open("es", OneRow.SHOWCASE, font = 1.3f, on = "long"); all("large-text") }
    @Test fun partsFourByThree() { open("en", OneRow.SHOWCASE, wide = 1440); all("4x3") }

    /** Choosing another place for the games: the row glides there, the ring with it, and no frame shows it out of its way. */
    @Test fun aChoiceGlides() {
        open("en", OneRow.SHOWCASE)
        val at = FocusMemory.get(home)!!
        val was = box(at)
        val beside = box("s:gba").center.x
        besideKey = "s:gba"
        strip("parts-glide") { Store.updateSettings { it.copy(look = it.look.copy(oneRow = OneRow.PANORAMA)) } }
        val ys = path.map { it.y }
        assertTrue("it goes down: $ys", ys.last() > ys.first() + 40f)
        assertTrue("not at once: $ys", ys[1] < ys.first() + (ys.last() - ys.first()) * 0.5f)
        assertEquals("the icon beside it starts where it was", beside, besideFirst!!, 14f)
        assertEquals("the size it had, to begin with", was.width, firstBox!!.width, was.width * 0.06f)
        for ((a, b) in ys.zipWithNext()) assertTrue("only onwards: $ys", b >= a - 1f)
        settle(600)
        assertEquals("and stays", ys.last(), box(at).center.y, 1.5f)
    }

    /** The banner's game is the same while its tile is highlighted and after a step aside, and never a hidden one. */
    @Test fun theBannerKeepsItsGame() {
        open("en", OneRow.MARQUEE)
        val now = System.currentTimeMillis()
        val first = BannerPicks.shown.still("s:snes", now)
        assertNotNull(first)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(500); press(KeyEvent.KEYCODE_DPAD_LEFT); settle(500)
        assertEquals(first, BannerPicks.shown.still("s:snes", System.currentTimeMillis()))
        rule.runOnUiThread { Store.update(first!!) { it.copy(hidden = true) } }
        settle(800)
        picture("parts-hidden")
        rule.runOnUiThread { Store.update(first!!) { it.copy(hidden = false) } }
    }

    /** With two screens the buttons are told on the row's own, or only on the bottom one where that was chosen; with one, all at its foot. */
    @Test fun hints() {
        val was = ScreenRoles.hasBottom
        try {
            open("en", OneRow.MARQUEE)
            for ((two, at) in listOf(true to null, true to "bottom", false to null)) {
                val below = at == "bottom"
                rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(hintsAt = at)) }; ScreenRoles.hasBottom = two; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = !two) } }
                settle(1500)
                picture(if (below) "hints-two-screens-bottom" else if (two) "hints-two-screens" else "hints-one-screen")
                assertEquals("two screens: $two, chosen: $at", below, rowHintsBelow())
                assertEquals(!two, rowHintsAtFoot())
                assertEquals("X is told on the other screen, chosen: $at", below, xSwapHint())
            }
        } finally { rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(hintsAt = null)) }; ScreenRoles.hasBottom = was; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } } }
    }

    /** No picture anywhere: the game's cover on its system's colour. */
    @Test fun aBannerWithoutArt() {
        open("en", OneRow.MARQUEE)
        val games = Libraries.all.orEmpty().first { it.platform.id == "snes" }.games
        val was = games.associate { it.key to it.meta }
        rule.runOnUiThread { for (g in games) Store.update(g.key) { it.copy(hero = null, screenshot = null, titleScreen = null, logo = null) } }
        settle(1500)
        picture("parts-no-art")
        rule.runOnUiThread { for ((k, m) in was) Store.update(k) { m } }
    }

    @Test fun showcase() = shoot("showcase-en", "en", OneRow.SHOWCASE)
    @Test fun showcaseArabic() = shoot("showcase-ar", "ar", OneRow.SHOWCASE)

    @Test fun showcaseOnAGame() = shoot("showcase-game", "en", OneRow.SHOWCASE, on = "game")
    @Test fun showcaseOnAGameArabic() = shoot("showcase-game-ar", "ar", OneRow.SHOWCASE, on = "game")
    /** With no screenshots there is nothing under its name, which is larger. */
    @Test fun showcaseOnAPlainGame() = shoot("showcase-game-plain", "en", OneRow.SHOWCASE, on = "plain")
    @Test fun achievements() {
        open("en", OneRow.SHOWCASE, on = "won")
        // Forgotten as the home comes to the front, so told after that; the game is then come back to.
        val progress = io.github.zahakj.tandem.RetroAchievements.Progress(1, "", 48, 31, false, emptyList())
        io.github.zahakj.tandem.RetroAchievements.javaClass.getDeclaredField("progressCache").apply { isAccessible = true }.let { f ->
            @Suppress("UNCHECKED_CAST")
            (f.get(io.github.zahakj.tandem.RetroAchievements) as HashMap<Int, Pair<Long, Any>>)[1] = System.currentTimeMillis() to progress
        }
        press(KeyEvent.KEYCODE_DPAD_LEFT); settle(800)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(2500)
        picture("showcase-game-achievements")
    }
    /** As long as a title gets in German: smaller, on two lines, and whole. */
    @Test fun longTitle() = shoot("showcase-game-long", "es", OneRow.SHOWCASE, on = "long")
    @Test fun longTitleLineup() = shoot("lineup-game-long", "es", OneRow.LINEUP, on = "long")
    @Test fun lineupOnAGame() = shoot("lineup-game", "en", OneRow.LINEUP, on = "game")
    @Test fun gameSwapped() = shoot("showcase-game-swapped", "en", OneRow.SHOWCASE, on = "game", swap = true)

    /** A logo ten times as wide as it is tall is whole on the banner and under the row. */
    @Test fun wideLogo() {
        val f = File(dir, "wide-logo.png")
        val b = Bitmap.createBitmap(2000, 200, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        c.drawColor(android.graphics.Color.rgb(230, 170, 40))
        val p = android.graphics.Paint().apply { color = android.graphics.Color.RED; textSize = 150f; isAntiAlias = true; isFakeBoldText = true }
        c.drawRect(0f, 0f, 40f, 200f, p); c.drawRect(1960f, 0f, 2000f, 200f, p)
        p.color = android.graphics.Color.BLACK; p.textSize *= 1840f / p.measureText("The Long Way Round the Lighthouse"); c.drawText("The Long Way Round the Lighthouse", 80f, 150f, p)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val style = io.github.zahakj.tandem.data.FolderStyle(logo = io.github.zahakj.tandem.data.FolderStyle.LOGO_FILE, logoFile = f.path)
        logo = style
        try { shoot("wide-logo", "en", OneRow(name = "logo")) } finally { logo = null }
    }
    private var logo: io.github.zahakj.tandem.data.FolderStyle? = null

    @Test fun showcaseOnTheCard() = shoot("showcase-card", "en", OneRow.SHOWCASE, on = HomeExtras.RESUME)
    @Test fun showcaseSwapped() = shoot("showcase-swapped", "en", OneRow.SHOWCASE, swap = true)
    @Test fun lineup() = shoot("lineup-en", "en", OneRow.LINEUP)
    @Test fun lineupArabic() = shoot("lineup-ar", "ar", OneRow.LINEUP)
    @Test fun classic() = shoot("classic-en", "en", null)

    /** What someone whose one row is Classic is asked, once. */
    @Test fun offer() {
        open("en", null)
        rule.runOnUiThread { Store.updateSettings { it.copy(rowOffered = false) } }
        assertTrue(RowOffer.due(Store.allSettings))
        settle(3000)
        assertTrue("it comes by itself", RowOffer.open)
        assertTrue("no answer yet", !Store.allSettings.rowOffered)
        picture("offer")
        val before = Store.allSettings.look
        rule.runOnUiThread { RowOffer.close(take = false) }
        assertEquals("Keep changes nothing", before, Store.allSettings.look)
        assertTrue("an answer is the last", Store.allSettings.rowOffered)
        rule.runOnUiThread { RowOffer.show(); RowOffer.close(take = true) }
        assertEquals(OneRow.SHOWCASE, Store.allSettings.look.oneRow)
    }

    /** Every option of every row about one row, as its picture shows it, a line each: all different. */
    @Test fun options() {
        open("en", OneRow.SHOWCASE)
        val rows = oneRowSettingRows(Store.allSettings.look)
        for ((page, some) in rows.chunked(4).withIndex()) {
        shown.value = {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                for (r in some) Row(Modifier.weight(1f)) {
                    androidx.compose.material3.Text(r.label, Modifier.width(150.dp), color = Color.White)
                    for ((id, name) in r.options.orEmpty()) androidx.compose.foundation.layout.Column(Modifier.width(190.dp).padding(2.dp)) {
                        Box(Modifier.weight(1f).fillMaxSize()) { r.optionLook!!(id) }
                        androidx.compose.material3.Text(name, color = Color.Gray, maxLines = 1, fontSize = 9.sp)
                    }
                }
            }
        }
        settle(600)
        picture("options-$page")
        }
    }

    // ---- What it does ----

    private fun ring() = IconGrid.row!!.box()!!
    private fun keys() = IconGrid.home!!.slots.filter { it.isNotEmpty() }
    private fun box(key: String) = SwapFx.tiles[key]!!.boundsInRoot()

    /** Quick presses one way and the other, a frame or two apart: the ring never leaves its place and the row never passes it. */
    @Test fun theRingAndTheRowStayTogether() {
        open("en", OneRow.SHOWCASE, on = null)
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(300) }
        val still = ring()
        assertEquals("in the middle of the screen", 960f, still.center.x, 2f)
        val order = keys()
        for ((n, turn) in listOf(1, 1, 1, -1, -1, 1, -1, 1, 1, -1, -1, -1, 1, 1).withIndex()) {
            press(if (turn > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
            val to = FocusMemory.get(home)!!
            assertTrue(to in order)
            var last = Float.MAX_VALUE
            var side = 0f
            repeat(1 + n % 3) { f ->
                frame()
                assertEquals("press $n, frame $f: the ring keeps its place", still.center.x, ring().center.x, 1.5f)
                assertEquals(still.width, ring().width, 1.5f)
                val off = box(to).center.x - 960f
                assertTrue("press $n, frame $f: the row only comes nearer ($last to $off)", abs(off) <= last + 1f)
                if (side == 0f) side = off else assertTrue("press $n, frame $f: and never passes", off * side >= -2f)
                last = abs(off)
            }
        }
        settle(600)
        assertEquals("at rest the tile is in the ring", ring().center.x, box(FocusMemory.get(home)!!).center.x, 1.5f)
    }

    /** In the dock the row names what is highlighted there, never the first tile of the grid; back up, the tile again. */
    @Test fun theDockIsNamedToo() {
        open("en", OneRow.SHOWCASE, on = "game")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun told() = Snapshot.withoutReadObservation { IconGrid.told(emptyList(), ctx)?.title }
        val tile = told()
        press(KeyEvent.KEYCODE_DPAD_DOWN); settle(900)
        assertTrue("down goes to the dock: ${FocusMemory.get(home)}", IconGrid.lastDock in IconGrid.dockKeys && IconGrid.spot == null)
        repeat(IconGrid.dockKeys.size) { press(KeyEvent.KEYCODE_DPAD_LEFT); settle(200) }
        for ((i, key) in IconGrid.dockKeys.withIndex()) {
            if (i > 0) { press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(900) }
            assertEquals(key, IconGrid.lastDock)
            val name = if (i == 0) "All apps" else Dock.builtIn(key.removePrefix("app:"))?.title ?: io.github.zahakj.tandem.RunningGames.appLabel(ctx, key.removePrefix("app:"))
            assertEquals(name, told())
            assertEquals(Unit, rule.runOnUiThread { val was = io.github.zahakj.tandem.Selection.current; io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.App("a.list.app"); assertEquals("the apps list is not the dock", name, told()); io.github.zahakj.tandem.Selection.current = was })
            // Its name stands over the dock, not under the icon in the middle: nearer to the dock than to the ring.
            val at = rule.onAllNodes(androidx.compose.ui.test.hasText(name!!)).fetchSemanticsNodes().map { it.boundsInRoot }.first { it.right < 1920f }
            val dock = SwapFx.dock!!.boundsInRoot()
            assertTrue("$name at $at, the dock at $dock", at.bottom <= dock.top + 2f && dock.top - at.bottom < 90f)
            picture("dock-$i")
        }
        press(KeyEvent.KEYCODE_DPAD_UP); settle(900)
        picture("dock-back")
        assertEquals("up is the tile it came from", tile, told())
    }

    /** The very next frame after a press the row has moved. */
    @Test fun aPressAnswersOnTheNextFrame() {
        open("en", OneRow.SHOWCASE, on = null)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(400)
        // The screen's own frames after the press, told by its clock.
        val told = ArrayList<String?>()
        val was = IconGrid.spot?.key
        var pressed: String? = null
        val on = rule.activity
        rule.runOnUiThread {
            tap(on, KeyEvent.KEYCODE_DPAD_RIGHT)
            pressed = IconGrid.spot?.key
            val frames = android.view.Choreographer.getInstance()
            fun next() { frames.postFrameCallback { told += IconGrid.spot?.key; if (told.size < 4) next() } }
            next()
        }
        val to = FocusMemory.get(home)!!
        val before = box(to).center.x
        frame()
        assertTrue("the row moved: ${before - box(to).center.x} px", before - box(to).center.x > 40f)
        repeat(4) { frame() }
        assertEquals("four frames were seen", 4, told.size)
        assertTrue("the highlight has its frame alone: $was, $pressed as it is pressed, then $told", told[0] != to)
        assertEquals("the details come on the next", to, told[1])
    }

    /** What can be touched and focused is what is drawn: each tile's own box, side by side, the chosen one in the ring. */
    @Test fun tilesAreWhereTheyAreDrawn() {
        for (lang in listOf("en", "ar")) {
            if (lang == "en") open("en", OneRow.SHOWCASE, on = null) else { rule.runOnUiThread { Lang.choose("ar") }; settle(2500) }
            repeat(3) { press(if (lang == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT); settle(400) }
            val at = FocusMemory.get(home)!!
            val r = ring()
            val chosen = box(at)
            assertTrue("$lang: ring $r, tile $chosen", abs(chosen.center.x - r.center.x) < 2f && chosen.width >= r.width * 0.98f)
            val near = keys().filter { SwapFx.tiles[it]?.isAttached == true }.map { it to box(it) }.filter { it.second.left > 1f && it.second.right < 1919f && it.second.width > 1f }.sortedBy { it.second.left }
            assertTrue("$lang: several tiles in view: ${near.size}", near.size >= 4)
            for ((a, b) in near.zipWithNext()) assertTrue("$lang: ${a.first} ends before ${b.first} begins", a.second.right < b.second.left)
            val sizes = near.map { it.second.width }
            assertEquals("$lang: the chosen one is the largest", sizes.max(), chosen.width, 0.5f)
        }
    }

    @OptIn(InternalComposeTracingApi::class)
    private fun composed(what: () -> Unit): Map<String, Int> {
        val n = HashMap<String, Int>()
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { val f = info.substringBefore(" (").substringAfterLast('.'); n[f] = (n[f] ?: 0) + 1 }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = true
        })
        try { what() } finally {
            // None can be taken off again: one that is not tracing is the same.
            Composer.setTracer(object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                override fun traceEventEnd() {}
                override fun isTraceInProgress() = false
            })
        }
        return n
    }

    /** One step: two tiles change places and nothing else of the row is composed; the whole glide after it composes no tile. */
    @Test fun aStepComposesOnlyWhatChanged() = steps(OneRow.SHOWCASE)
    @Test fun aStepWithABannerAndGamesComposesOnlyWhatChanged() = steps(OneRow(above = "banner"))

    /** From app to app in the dock only the name is new: what stands above stays, and nothing is built above or below. */
    @Test fun aStepInTheDockBuildsNoPart() = dockSteps("banner", "inside")
    @Test fun aStepInTheDockBuildsNoGames() = dockSteps("inside", "banner")

    private fun dockSteps(above: String, under: String) {
        open("en", OneRow(above = above, under = under))
        settle(600)
        press(KeyEvent.KEYCODE_DPAD_DOWN); settle(900)
        assertTrue(IconGrid.inDock)
        picture("dock-under-$above")
        val seen = composed { press(KeyEvent.KEYCODE_DPAD_LEFT); repeat(40) { frame() }; press(KeyEvent.KEYCODE_DPAD_RIGHT); repeat(40) { frame() } }
        assertTrue("the dock's app is named: $seen", (seen["RowName"] ?: 0) >= 1)
        for (part in listOf("InsideStrip", "InsideCard", "RowBanner", "BannerCard", "BigFacts")) assertEquals("$above: $part", 0, seen[part] ?: 0)
    }

    private fun steps(row: OneRow) {
        open("en", row, on = null)
        repeat(2) { press(KeyEvent.KEYCODE_DPAD_RIGHT); settle(500) }
        val log = StringBuilder()
        for ((name, code) in listOf("right" to KeyEvent.KEYCODE_DPAD_RIGHT, "right again" to KeyEvent.KEYCODE_DPAD_RIGHT, "left" to KeyEvent.KEYCODE_DPAD_LEFT)) {
            val before = SwapFx.tiles.filterValues { it.isAttached }.keys.toSet()
            val first = composed { press(code); frame() }
            // The row has slid on by then: a tile that comes in at the edge is composed for the first time.
            val came = (SwapFx.tiles.filterValues { it.isAttached }.keys - before).size
            val rest = composed { repeat(30) { frame() } }
            log.appendLine("$name, the frame of the press: ${first.toSortedMap()}, tiles come in: $came").appendLine("$name, the 30 after: ${rest.toSortedMap()}")
            File(dir, "composed.txt").writeText(log.toString())
            assertEquals("$name: the grid itself is not composed", 0, (first["TileGrid"] ?: 0) + (rest["TileGrid"] ?: 0))
            assertEquals("$name: nor the home", 0, (first["IconGridHome"] ?: 0) + (rest["IconGridHome"] ?: 0))
            assertTrue("$name: only the tile left, the tile reached and $came come in: ${first["IconTile"]}", (first["IconTile"] ?: 0) in 1..2 + came)
            assertTrue("$name: sliding there brings in new tiles at the edge at most: ${rest["IconTile"]}", (rest["IconTile"] ?: 0) <= 3)
            // Which frame they come in is aPressAnswersOnTheNextFrame's: the screen's own frames run on by themselves here.
            val told = (first["OneRowDetails"] ?: 0) + (rest["OneRowDetails"] ?: 0)
            assertTrue("$name: the details come once: $told", told in 1..2)
            settle(500)
        }
        File(dir, "composed.txt").writeText(log.toString())
    }

    private companion object {
        const val LONG = "Die außergewöhnlichen Abenteuer der Leuchtturmwärterin: Rückkehr zur Sturminsel"
        const val STORY = "A quiet village wakes to find its river gone. Follow the dry bed up into the hills, help the people you meet on the way, and learn why the water left. Every season changes what you can reach, and nobody hurries you."
    }

    /** Where the highlighted tile was in each frame of the last [strip]. */
    private val path = ArrayList<androidx.compose.ui.geometry.Offset>()
    private var firstBox: androidx.compose.ui.geometry.Rect? = null

    /** A second tile for [strip] to follow, and its middle in the first frame. */
    private var besideKey: String? = null
    private var besideFirst: Float? = null

    /** The first screen after [what], a frame at a time, small, in one picture. */
    private fun strip(name: String, what: () -> Unit) {
        val at = FocusMemory.get(home)!!
        val cells = ArrayList<Bitmap>()
        path.clear(); path += box(at).center
        rule.runOnUiThread { what() }
        for (f in 1..18) {
            frame(); Thread.sleep(10)
            if (f == 1) { firstBox = box(at); besideFirst = besideKey?.let { box(it).center.x } }
            path += box(at).center
            if (f % 2 == 1 || f < 5) { val b = SettingsClarityShot.picture(rule.activity); cells += Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, 0, 1920, 1080), 640, 360, true); b.recycle() }
        }
        val sheet = Bitmap.createBitmap(640 * 3, 360 * ((cells.size + 2) / 3), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(sheet)
        cells.forEachIndexed { i, b -> c.drawBitmap(b, (i % 3) * 640f, (i / 3) * 360f, null) }
        File(dir, "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** And from one row to two. */
    @Test fun zoomOut() { open("en", OneRow.SHOWCASE); strip("zoom-out") { IconGrid.zoom(1) } }
    @Test fun zoomOutClassic() { open("en", null); strip("zoom-out-classic") { IconGrid.zoom(1) } }

    /** The same with Classic, to compare. */
    @Test fun zoomClassic() { open("en", null, rows = 2); strip("zoom-in-classic") { IconGrid.zoom(-1) } }

    /** From two rows to one and back with L1 and R1: the highlighted tile glides, its size with it, and ends in its place. */
    @Test fun zoomGlides() {
        open("en", OneRow.SHOWCASE, rows = 2)
        val at = FocusMemory.get(home)!!
        val was = box(at)
        strip("zoom-in") { IconGrid.zoom(-1) }
        val first = firstBox!!
        assertTrue("no jump in the first frame: $was, $first", abs(first.width - was.width) < was.width * 0.3f)
        for ((a, b) in path.zipWithNext()) assertTrue("no jump on the way: $path", (b - a).getDistance() < 160f)
        settle(1500)
        assertNotNull(IconGrid.row)
        assertEquals(ring().center.x, box(at).center.x, 2f)
        rule.runOnUiThread { IconGrid.zoom(1) }
        settle(1500)
        assertEquals("back as it was", was.width, box(at).width, 2f)
        assertEquals(null, IconGrid.row)
    }
}
