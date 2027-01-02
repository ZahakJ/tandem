package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.Duration

/** New games as presents, by the buttons: what A does, what both screens show, and the paper coming off. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1600dp-h1760dp-land-mdpi")
class NewWrapShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "wrap").apply { mkdirs() }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) {
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle()
            if (it % 6 == 0) Thread.sleep(8)
        }
    }

    private fun picture(name: String) = File(dir, "$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    private fun key(code: Int) = rule.runOnUiThread { for (down in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) rule.activity.dispatchKeyEvent(KeyEvent(down, code)) }
    private fun a() = key(KeyEvent.KEYCODE_BUTTON_A)
    private fun bus(b: Button) = rule.runOnUiThread { Buttons.press(b) }
    /** How often a game was asked to start since the last look. */
    private fun starts(): Int = ShadowLog.getLogs().count { it.tag == "Tandem" && it.msg.startsWith("Not started") }.also { ShadowLog.clear() }

    /** Asked to start once: it looks at the files first, on a thread of its own. */
    private fun startedOnce(what: String = "started once") {
        fun n() = ShadowLog.getLogs().count { it.tag == "Tandem" && it.msg.startsWith("Not started") }
        for (i in 1..40) { if (n() > 0) break; Thread.sleep(50); settle(32) }
        settle(100); assertEquals(what, 1, starts())
    }

    /** All that is written on the screens or said to a screen reader, [under] a place of them alone. */
    private fun words(under: String? = null): List<String> {
        fun of(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty() + n.children.flatMap(::of)
        val from = if (under == null) androidx.compose.ui.test.isRoot() else androidx.compose.ui.test.hasTestTag(under)
        return rule.onAllNodes(from, useUnmergedTree = true).fetchSemanticsNodes().flatMap(::of)
    }

    /** No present's name anywhere, nor the line of them a heart makes. */
    private fun secret(where: String) = assertEquals("$where gives away", emptyList<String>(), given())

    /** The names of presents that are written, each with its place and what is written around it; only of what is [wide] pixels or more. */
    private fun given(wide: Float = 0f): List<String> {
        val names = Libraries.all!!.flatMap { it.games }.filter { NewWrap.hides(it) }.map { it.title }.toSet()
        fun own(n: androidx.compose.ui.semantics.SemanticsNode) =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty()
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<String> = own(n) + n.children.flatMap(::all)
        fun of(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            own(n).filter { it.removeSuffix("  ♥") in names && n.boundsInRoot.width >= wide }.map { "$it at ${n.boundsInRoot} beside ${generateSequence(n.parent) { it.parent }.take(4).map { all(it).take(8) }.toList()}" } + n.children.flatMap(::of)
        return rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::of)
    }

    private fun note(s: String) = File(dir, "notes.txt").appendText(s + "\n")

    private lateinit var games: List<Game>

    private fun begin(tag: String = "en", motion: Boolean = true, look: (Look) -> Look) {
        SettingsClarityShot.start(ctx)
        // The presents of the test before this one.
        Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }; NewWrap.arrived(ctx, emptyList(), emptySet(), emptySet())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        games = Libraries.all!!.maxBy { it.games.size }.games.sortedBy { it.title }
        Store.updateAll(Libraries.all!!.flatMap { it.games }.associate { g -> g.key to { m: GameMeta -> m.copy(playCount = 0, lastPlayed = 0, playSeconds = 0, hidden = false) } })
        Store.updateSettings { it.copy(watchFolders = false, welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, reduceMotion = !motion, look = look(it.look.copy(oneRow = null, wrapNew = true))) }
        Toasts.message = null; ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = false
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null; Nav.closeOverlays(); ConsoleWorld.reset()
        while (Nav.back()) Unit
        // Nor what the last one had highlighted: the grid keeps the first name it is given, unseen in one row, for when its line shows again.
        Selection.current = Selected.Home; IconGrid.spot = null
        Nav.route = Route.Home; FocusMemory.forget(Route.Home.key)
        rule.mainClock.autoAdvance = false
    }

    /** A screen in pixels, how dense it is and how large its letters are. */
    private class Glass(val w: Int, val h: Int, val density: Float = 2f, val font: Float = 1f)

    @Composable private fun On(g: Glass, content: @Composable () -> Unit) {
        val here = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current).apply { screenWidthDp = (g.w / g.density).toInt(); screenHeightDp = (g.h / g.density).toInt(); fontScale = g.font }
        CompositionLocalProvider(LocalDensity provides Density(g.density, g.font), androidx.compose.ui.platform.LocalConfiguration provides here) {
            Box(Modifier.size((g.w / g.density).dp, (g.h / g.density).dp).clipToBounds()) { content() }
        }
    }

    /** Both screens, the top one over the other. */
    private fun show(top: Glass = Glass(1600, 900), low: Glass = Glass(960, 860)) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(top.density, 1f)) {
            Themes.Driver()
            TandemTheme {
                Column(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
                    On(top) { SwapStage(ScreenSlot.Top) { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    if (!ScreenRoles.alone) On(low) {
                        CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) { Wallpaper(ScreenSlot.Bottom, Palette.Night); BottomContent() }
                    }
                }
            }
        }
    }

    private fun wrap(vararg g: Game) = rule.runOnUiThread {
        val all = Libraries.all!!.flatMap { it.games }.map { it.key }.toSet()
        NewWrap.arrived(ctx, Libraries.all!!, all - g.map { it.key }.toSet() + "one that was there", emptySet())
    }

    private fun page(view: String, tag: String = "en", motion: Boolean = true, at: Int = 0, one: Boolean = false, top: Glass = Glass(1600, 900), low: Glass = Glass(960, 860), look: (Look) -> Look = { it }) {
        begin(tag, motion) { look(it.copy(homeLayout = "shelves", gameViews = mapOf("shelves" to view))) }
        val id = Libraries.of(games[0])!!.platform.id
        Nav.route = Route.System(id)
        FocusMemory.remember(Nav.route.key, prefix(view) + games[at].key)
        if (one) ScreenRoles.hasBottom = false
        show(top, low); settle(1500)
        wrap(games[1], games[2]); settle(500); starts()
    }

    private fun prefix(view: String) = when (view) { "shelf", "case" -> "game:"; "grid" -> "g:"; else -> "" }
    private fun lit(): Game? = (Selection.current as? Selected.GameItem)?.game
    private fun forward() = key(if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
    /** Onto [g], however the view is laid out. */
    private fun reach(g: Game) {
        for (k in listOf(0, KeyEvent.KEYCODE_DPAD_DOWN, 1, 1)) { if (lit()?.key == g.key) return; if (k == 1) forward() else if (k != 0) key(k); settle(250) }
        assertEquals("the highlight is on it", g.title, lit()?.title)
    }

    /** For the guide: two presents among the games that were there. */
    @Test fun guidePicture() {
        page("grid"); forward(); settle(350); if (lit()?.key != games[1].key) reach(games[1]); settle(1200)
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "guide.png").outputStream().use { android.graphics.Bitmap.createBitmap(b, 0, 0, 1600, 900).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun onTheShelf() = pressed("shelf")
    @Test fun inTheCase() = pressed("case")
    @Test fun inTheList() = pressed("list")
    @Test fun inTheCarousel() = pressed("carousel")
    @Test fun onTheGrid() = pressed("grid", film = true)
    @Test fun arabic() = pressed("grid", tag = "ar")
    @Test fun motionOff() = pressed("grid", motion = false)

    private fun pressed(view: String, tag: String = "en", motion: Boolean = true, film: Boolean = false) {
        page(view, tag, motion)
        val name = listOfNotNull(view, tag.takeIf { it != "en" }, "still".takeIf { !motion }).joinToString("-")
        picture("$name-beside")
        forward(); settle(350); if (lit()?.key != games[1].key) reach(games[1])
        settle(1200); picture("$name-on")
        secret("$name, the highlight on a present,")
        assertTrue("resting on it opens nothing", games[1].key in NewWrap.wrapped)
        assertNotNull("A says it unwraps", NewWrap.word(games[1]))
        a()
        if (film) repeat(84) { settle(16); picture("film/%03d".format(it)) } else { settle(if (motion) 480 else 80); picture("$name-opening"); settle(1100) }
        assertEquals("the first A starts nothing", 0, starts())
        assertFalse("open for good", games[1].key in NewWrap.wrapped)
        assertNull("done", NewWrap.openingOf(games[1].key)); assertNull("A plays now", NewWrap.word(games[1]))
        assertTrue("the other one waits", games[2].key in NewWrap.wrapped)
        rule.runOnUiThread { NewWrap.load(ctx) }; assertEquals("kept", setOf(games[2].key), NewWrap.wrapped)
        settle(600); picture("$name-open")
        a(); settle(300)
        startedOnce("the second A starts it")
    }

    /** Impatient hands: nothing starts while the paper comes off, and the press after it counts. */
    @Test fun pressedTwice() {
        page("grid"); forward(); settle(500); reach(games[1])
        a(); settle(48); a(); settle(160); a()
        assertEquals("nothing started", 0, starts())
        // Hurried, it is open in well under the whole time.
        settle(450); assertNull(NewWrap.openingOf(games[1].key)); assertEquals(0, starts())
        settle(250); a(); settle(200); startedOnce()
    }

    @Test fun leftWhileItOpens() {
        page("grid"); forward(); settle(500); reach(games[1])
        a(); settle(200); forward(); settle(150)
        assertEquals(games[2].key, lit()?.key)
        assertNotNull("it goes on by itself", NewWrap.openingOf(games[1].key)); picture("left-opening")
        // The next one opens beside it.
        a(); settle(100); assertNotNull(NewWrap.openingOf(games[2].key))
        settle(1300); assertNull(NewWrap.openingOf(games[1].key)); assertNull(NewWrap.openingOf(games[2].key))
        assertEquals(emptySet<String>(), NewWrap.wrapped); assertEquals(0, starts())
    }

    /** The page is gone before the paper is off: nothing is left behind, and A plays when one is back. */
    @Test fun pageLeftWhileItOpens() {
        page("grid"); forward(); settle(500); reach(games[1])
        a(); settle(150); rule.runOnUiThread { Nav.route = Route.Settings }; settle(1500)
        assertNull(NewWrap.openingOf(games[1].key)); assertEquals(0, starts())
        rule.runOnUiThread { NewWrap.press(ctx, games[1]) }; settle(200); startedOnce()
    }

    /** Started from elsewhere: no paper any more. Search plays at once, and says so. */
    @Test fun startedElsewhere() {
        page("grid"); forward(); settle(500); reach(games[1])
        rule.runOnUiThread { Nav.search = true }; assertNull("in search A plays", NewWrap.word(games[1]))
        rule.runOnUiThread { Nav.search = false; io.github.zahakj.tandem.Sessions.start(ctx, games[1], newPlay = true) }; settle(200)
        assertFalse(NewWrap.hides(games[1])); assertEquals(setOf(games[2].key), NewWrap.wrapped); picture("elsewhere")
        rule.runOnUiThread { io.github.zahakj.tandem.Sessions.finish(ctx) }
    }

    private fun untilOpen(g: Game) { for (i in 1..120) { if (NewWrap.openingOf(g.key) == null) return; settle(16) }; throw AssertionError("it never lies open") }

    /** A in the moment after the cover lies open: it starts when its turn comes, unless the player has gone on. */
    @Test fun aMomentEarly() {
        page("grid"); forward(); settle(500); reach(games[1])
        a(); settle(48); untilOpen(games[1]); a(); settle(32); forward(); settle(500)
        assertEquals("gone on, nothing starts", 0, starts()); reach(games[2])
        a(); settle(48); untilOpen(games[2]); a(); settle(48); assertEquals("not yet", 0, starts())
        settle(250); startedOnce("it waited for its turn")
    }

    /** Unwrap all with motion off, pressed twice: the second A falls on an open game, and starts nothing. */
    @Test fun allTwiceWithMotionOff() {
        page("grid", motion = false); wrap(*games.toTypedArray()); settle(500); starts()
        rule.runOnUiThread { NewWrap.all(ctx, games[0].key) }; settle(260)
        assertNull("open already", NewWrap.openingOf(games[0].key)); a(); settle(500); assertEquals(0, starts())
        a(); settle(200); startedOnce()
    }

    /** What is in a present is not shown behind its system either. */
    @Test fun noArtGivenAway() {
        page("grid"); val g = games.first { it.key !in NewWrap.wrapped && heroOf(listOf(it)) != null }
        wrap(g); assertNull(heroOf(listOf(g)))
    }

    /** The page left while its presents are still being drawn: none of them stays. */
    @Test fun leftWhileDrawn() {
        page("grid"); wrap(*games.toTypedArray()); settle(16)
        rule.activity.runOnUiThread { rule.activity.setContent { } }; settle(800)
        assertEquals("given back", 0, GiftPictures.bytes)
    }

    private val squares = mapOf("4x3" to Glass(960, 720, 1.5f), "4x3-large" to Glass(960, 720, 1.5f, 1.3f), "640" to Glass(640, 480, 1.33f), "640-large" to Glass(640, 480, 1.33f, 1.3f))

    /** A present's own page on small square screens: its words stay clear of the buttons, however many lines they take. */
    private fun square(name: String, tag: String) {
        page("grid", tag, low = squares[name]!!); forward(); settle(500); reach(games[1]); settle(900); picture("square-$name-$tag")
        fun at(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag(t), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.maxByOrNull { it.top }
        val words = at("present-words")!!; val hints = at("hint-pill")!!
        note("wrap square $name $tag: words ${words.top}..${words.bottom}, hints ${hints.top}..${hints.bottom}")
        assertTrue("$words over $hints", words.bottom <= hints.top); assertTrue("on the screen", words.top > 900f)
    }
    @Test fun square4x3() = square("4x3", "fr")
    @Test fun square4x3Large() = square("4x3-large", "fr")
    @Test fun square640() = square("640", "fr")
    @Test fun square640Large() = square("640-large", "fr")
    @Test fun square640Arabic() = square("640-large", "ar")

    /** The grid with presents where that small square screen is the only one. */
    private fun alone(name: String) {
        ScreenRoles.hasBottom = false
        page("grid", "fr", one = true, top = squares[name]!!); forward(); settle(500); reach(games[1]); settle(700); picture("alone-$name")
    }
    @Test fun alone4x3() = alone("4x3")
    @Test fun alone640() = alone("640")
    @Test fun alone640Large() = alone("640-large")

    /** Opens the menu with Y on a present, walks to Unwrap all and presses it; A and B while it goes. */
    @Test fun allAtOnce() {
        page("grid")
        wrap(*games.toTypedArray()); settle(500); picture("all-before")
        rule.runOnUiThread { Nav.openMenu(games[0]) }; settle(900); picture("all-menu")
        rule.runOnUiThread { Nav.closeMenus() }; settle(500)
        starts(); rule.runOnUiThread { NewWrap.all(ctx, games[0].key) }
        assertEquals("all open for good at once", emptySet<String>(), NewWrap.wrapped)
        repeat(84) { settle(16); picture("all/%03d".format(it)); if (it == 20) a() }
        for (g in games) assertNull(g.title, NewWrap.openingOf(g.key))
        assertEquals("A in the middle of it starts nothing", 0, starts())
        settle(300); a(); settle(200); startedOnce()
    }

    @Test fun allThenBack() {
        page("list"); wrap(*games.toTypedArray()); settle(500); picture("list-all")
        rule.runOnUiThread { NewWrap.all(ctx, games[0].key) }; settle(120)
        key(KeyEvent.KEYCODE_BACK); rule.runOnUiThread { Nav.route = Route.Home }; settle(1500)
        for (g in games) assertNull(g.title, NewWrap.openingOf(g.key))
        assertEquals(0, starts())
    }

    /** By touch: as with any game here the first tap highlights it, the next opens it, and one after that starts it. */
    @Test fun tapped() {
        page("grid"); val at = NewWrap.faces.first { it.key == games[1].key }.at.center
        fun tap() {
            val t = android.os.SystemClock.uptimeMillis()
            for (what in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                rule.runOnUiThread { rule.activity.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, what, at.x, at.y, 0)) }; settle(48)
            }
            settle(300)
        }
        tap(); assertEquals(games[1].key, lit()?.key); assertTrue("only highlighted", games[1].key in NewWrap.wrapped)
        tap(); assertFalse("opened", games[1].key in NewWrap.wrapped); assertEquals(0, starts())
        settle(1400); tap(); startedOnce()
    }

    /** One screen: the page itself says what A does. */
    @Test fun oneScreen() {
        ScreenRoles.hasBottom = false; page("grid", one = true); forward(); settle(500); reach(games[1]); settle(700); picture("one-on")
        assertTrue(ScreenRoles.alone); assertNotNull(NewWrap.word(games[1]))
        a(); settle(450); picture("one-opening"); settle(1100); picture("one-open"); assertEquals(0, starts())
        a(); settle(200); startedOnce()
    }

    /** All of them from inside a folder of the home's grid, and B in the middle of it. */
    @Test fun allInAFolder() {
        begin { it.copy(homeLayout = "grid") }
        // All but one: with nothing it may show, This week leaves the home, and the tiles move up.
        show(); settle(1800); wrap(*Libraries.all!!.flatMap { it.games }.filter { it.key != games.last().key }.toTypedArray()); settle(400)
        for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A)) { if (lit() != null) break; key(k); settle(900) }
        assertNotNull("in the folder", IconGrid.openFolder); starts()
        rule.runOnUiThread { NewWrap.all(ctx, lit()?.key) }; settle(300); picture("folder-wave")
        key(KeyEvent.KEYCODE_BACK); settle(1800); picture("folder-left")
        assertNull("B still goes back", IconGrid.openFolder)
        for (g in Libraries.all!!.flatMap { it.games }) assertNull(g.title, NewWrap.openingOf(g.key))
        assertEquals(emptySet<String>(), NewWrap.wrapped); assertEquals(0, starts())
    }

    /** Every home, the highlight on a present: what both screens give away. */
    private fun home(layout: String, keys: List<Int> = listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT), name: String = layout, look: (Look) -> Look = { it }) {
        begin { look(it.copy(homeLayout = layout)) }
        val all = Libraries.all!!.flatMap { it.games }
        // The ones played before keep their places; some of them are new all the same here.
        show(); settle(1800)
        wrap(*all.toTypedArray()); settle(400)
        for (k in listOf(0) + keys) { if (lit() != null) break; if (k != 0) key(k); settle(700); note("wrap home $name: after $k on ${Selection.current.javaClass.simpleName}") }
        settle(900); picture("home-$name"); starts()
        val g = lit()
        note("wrap home $name: on ${g?.title}, says ${NewWrap.word(g)}, wrapped ${g?.let { it.key in NewWrap.wrapped }}")
        if (g == null || g.key !in NewWrap.wrapped) return
        secret("home $name")
        val says = NewWrap.word(g)
        a(); settle(450); picture("home-$name-opening"); settle(1700); picture("home-$name-open")
        assertEquals("A does what it says", if (says == null) 1 else 0, starts())
    }

    /** A folder of the grid in each of its views, by X: the highlighted present stands wrapped, and A opens it, never the game. */
    @Test fun folderInEveryView() {
        begin { it.copy(homeLayout = "grid") }; show(); settle(1800)
        val some = games.take(6); var id = ""; val grid = IconGridStore.config
        try {
            rule.runOnUiThread { id = IconGridStore.createFolder("Some", some.map { "game:${it.key}" }, null, IconGrid.home!!, 0) }; settle(1200)
            rule.runOnUiThread { IconGrid.openFolder = id }; settle(1800)
            val seen = ArrayList<String>()
            for (n in 0 until 5) {
                wrap(*some.toTypedArray()); settle(900); starts()
                val view = IconGridStore.config.folders.first { it.id == id }.shownView(); seen += view
                val g = lit() ?: throw AssertionError("$view: nothing is highlighted")
                // Not the small covers in the folder's own icon, on the home behind it and by its name.
                picture("folder-view-$view"); assertEquals("a folder as $view gives away", emptyList<String>(), given(60f))
                a(); settle(450); picture("folder-view-$view-opening"); settle(1700)
                assertFalse("$view: opened", NewWrap.has(g)); assertEquals("$view: A only opens it", 0, starts())
                bus(Button.X); settle(1500)
            }
            assertEquals("every view", io.github.zahakj.tandem.data.FolderViews.ALL.map { it.first }.toSet(), seen.toSet())
        } finally { rule.runOnUiThread { IconGrid.openFolder = null; IconGridStore.update { grid } } }
    }

    /** As the library has it: a line of names keeps each on one line by its spaces. */
    private fun plain(s: String) = s.replace('\u00A0', ' ')

    /** Every present's name that stands anywhere, alone or in a line of others. */
    private fun named(): List<String> {
        val names = Libraries.all!!.flatMap { it.games }.filter { NewWrap.hides(it) }.map { it.title }
        return words().map(::plain).filter { w -> names.any { it in w } }
    }

    /** The presents the highlighted tile's line names: what the other screen shows of it. */
    private fun line(): List<String> = Libraries.all!!.flatMap { it.games }.filter { NewWrap.hides(it) && it.title in plain(IconGrid.spot?.blurb.orEmpty()) }.map { it.title }

    /** A folder highlighted on the home: its icon, its line and the picture behind it. Some of its games are presents, then all. */
    @Test fun folderTellsNothing() {
        begin { it.copy(homeLayout = "grid") }; val some = games.take(6); val grid = IconGridStore.config; var id = ""
        Store.updateAll(some.take(2).associate { g -> g.key to { m: GameMeta -> m.copy(favorite = true) } })
        try {
            show(); settle(1500)
            rule.runOnUiThread { id = IconGridStore.createFolder("Some", some.map { "game:${it.key}" }, null, IconGrid.home!!, 0) }; settle(900)
            rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "folder:$id"); Nav.focusTick++ }; settle(1500); picture("folder-bare")
            wrap(*some.take(2).toTypedArray()); settle(1800); picture("folder-some"); val two = named() + line()
            wrap(*some.toTypedArray()); settle(1800); picture("folder-all"); val six = named() + line()
            assertEquals("two of them", emptyList<String>(), two); assertEquals("all of them", emptyList<String>(), six)
            rule.runOnUiThread { for (g in some) NewWrap.started(ctx, g.key) }; settle(1800); picture("folder-opened")
            assertTrue("opened, it names them again", some[0].title in plain(IconGrid.spot!!.blurb))
        } finally { rule.runOnUiThread { IconGridStore.update { grid } } }
    }

    /** The widgets that show games, in each of their styles, every game a present. */
    @Test fun widgetsTellNothing() {
        begin { it.copy(homeLayout = "grid") }
        val all = Libraries.all!!.flatMap { it.games }
        Store.updateAll(all.take(9).associate { g -> g.key to { m: GameMeta -> m.copy(favorite = true) } })
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) { TandemTheme {
            Column(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (id in listOf("favorites", "recent", "random")) { val kind = WidgetKinds.byId(id)!!
                    for (style in kind.styles) androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((size, w, h) in listOf(Triple(io.github.zahakj.tandem.data.WidgetSize.Small, 92, 92), Triple(io.github.zahakj.tandem.data.WidgetSize.Medium, 194, 92), Triple(io.github.zahakj.tandem.data.WidgetSize.Wide, 300, 130), Triple(io.github.zahakj.tandem.data.WidgetSize.Tall, 194, 130)))
                            if (size in kind.sizes) Box(Modifier.size(w.dp, h.dp)) { WidgetView(WidgetStyles.wear(io.github.zahakj.tandem.data.Widget("$id-${style.id}-$size", id, size), kind, style), size, Modifier.fillMaxSize(), interactive = false, grid = true) }
                    }
                }
            }
        } } }
        settle(1200); wrap(*all.toTypedArray()); settle(1500); picture("widgets"); assertEquals(emptyList<String>(), named())
    }

    /** Gives [some] another cover of the same size, one plain colour. */
    private fun recover(some: List<Game>) = Store.updateAll(some.associate { g ->
        val was = Libraries.of(g)!!.box(g)!!
        val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeFile(was.path, this) }
        val to = File(ctx.cacheDir, "other/${was.nameWithoutExtension}.png").apply { parentFile!!.mkdirs() }
        val b = android.graphics.Bitmap.createBitmap(size.outWidth, size.outHeight, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFF00FF.toInt()) }
        to.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        g.key to { m: GameMeta -> m.copy(box = to.path) }
    })

    /** How many pixels of each place in [at] another cover changes, leaving out what moves by itself. */
    private fun changed(some: List<Game>, vararg at: android.graphics.Rect): List<Int> {
        fun now() = SettingsClarityShot.picture(rule.activity).let { b -> at.map { r -> IntArray(r.width() * r.height()).also { b.getPixels(it, 0, r.width(), r.left, r.top, r.width(), r.height()) } } }
        fun far(a: Int, b: Int) = maxOf(kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255)), kotlin.math.abs((a shr 8 and 255) - (b shr 8 and 255)), kotlin.math.abs((a and 255) - (b and 255)))
        val a = now(); settle(1500); val b = now()
        rule.runOnUiThread { recover(some) }; settle(2500); val c = now()
        return at.indices.map { k -> a[k].indices.count { far(a[k][it], b[k][it]) <= 1 && far(b[k][it], c[k][it]) > 4 } }
    }

    /** Dimmed piece by piece, a present looks the same whatever its cover; the cover drawn under the paper, as it was, shows through. */
    @Test fun dimmedPaperHidesTheCover() {
        begin(motion = false) { it }; val g = games[1]
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) { TandemTheme {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
                @Composable fun Dim(content: @Composable () -> Unit) = Box(Modifier.size(200.dp).graphicsLayer { alpha = 0.4f; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }) { content() }
                Dim { GameArt(g, wraps = true) }
                Dim { GameArt(g, told = true); WrapOver(g) }
            }
        } } }
        settle(900); wrap(g); settle(1500); picture("dimmed")
        val (now, before) = changed(listOf(g), android.graphics.Rect(0, 0, 400, 400), android.graphics.Rect(400, 0, 800, 400)); note("wrap dimmed: $now pixels, as it was $before")
        assertEquals("its cover", 0, now); assertTrue("as it was, this finds it", before > 10_000)
    }

    /** The homes that dim the tiles beside the highlight: another cover in every present changes nothing on the screen. */
    private fun dimmed(name: String, layout: String, keys: List<Int>, look: (Look) -> Look = { it }) {
        begin(motion = false) { look(it.copy(homeLayout = layout)) }
        val all = Libraries.all!!.flatMap { it.games }
        show(); settle(1800); wrap(*all.toTypedArray()); settle(900)
        for (k in keys) { if (lit() != null) break; key(k); settle(700) }
        assertTrue(NewWrap.has(lit()!!)); settle(1500); picture("dimmed-$name")
        // Below the bar, whose clock goes on.
        val n = changed(all, android.graphics.Rect(0, 90, 1600, 900)).single(); picture("dimmed-$name-other")
        note("wrap dimmed $name: $n pixels"); assertEquals("$name: pixels another cover changes", 0, n)
    }
    @Test fun dimmedSpotlight() = dimmed("spotlight", "spotlight", listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
    @Test fun dimmedOneRow() = dimmed("onerow", "grid", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A)) { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }
    @Test fun dimmedOrbit() = dimmed("orbit", "orbit", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP))
    @Test fun dimmedPrism() = dimmed("prism", "prism", listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_DOWN))

    /** Spotlight offers no story of a present, on either screen; opened, it does. */
    @Test fun spotlightHasNoMore() {
        begin { it.copy(homeLayout = "spotlight") }
        val all = Libraries.all!!.flatMap { it.games }
        Store.updateAll(all.associate { g -> g.key to { m: GameMeta -> m.copy(description = "A long story of its own. ".repeat(20)) } })
        show(); settle(1800); wrap(*all.toTypedArray()); settle(600)
        for (k in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)) { if (lit() != null) break; key(k); settle(700) }
        val more = listOf(io.github.zahakj.tandem.R.string.home_spotlight_hint_more, io.github.zahakj.tandem.R.string.screens_hint_more).map { ctx.getString(it) }
        assertTrue(NewWrap.has(lit()!!)); picture("spotlight-present"); val offered = words().filter { it in more }
        bus(Button.X); settle(400); val opened = SpotlightMode.storyOpen; SpotlightMode.storyOpen = false
        assertEquals("offered", emptyList<String>(), offered); assertFalse("nor does X open it", opened); assertEquals(emptyList<String>(), named())
        a(); settle(1900); picture("spotlight-open"); assertTrue("opened, it is there", words().any { it in more })
    }

    /** The picture beside the list is there as the paper is off, not a moment later. */
    @Test fun listOpensWithItsPicture() {
        page("list"); reach(games[1]); settle(900); a()
        // The very frames around it: nothing waits for a picture to be read.
        var after = -1
        for (i in 1..200) { settle(16); if (after < 0 && NewWrap.openingOf(games[1].key) == null) after = 0; if (after >= 0) picture("list-after-${after++}"); if (after > 11) break }
        settle(900); picture("list-after-late")
    }

    /** Found by its name, a present is still one. */
    @Test fun searchTellsNothing() {
        page("grid"); val g = games[1]
        rule.runOnUiThread { SearchState.query = g.title.take(5); Nav.search = true }; settle(1500); picture("search")
        val told = given(); rule.runOnUiThread { SearchState.query = ""; Nav.closeOverlays() }; settle(300)
        assertEquals(emptyList<String>(), told)
    }

    /** A present on the Carousel: its box has no back to turn to, until it is opened. */
    @Test fun noBackOfAPresent() {
        begin { it.copy(homeLayout = "carousel") }; CarouselMode.turned = false
        show(); settle(1800); wrap(*Libraries.all!!.flatMap { it.games }.toTypedArray()); settle(600)
        if (lit() == null) { key(KeyEvent.KEYCODE_DPAD_UP); settle(600) }
        val g = lit()!!; val back = ctx.getString(io.github.zahakj.tandem.R.string.home_carousel_back)
        assertTrue(NewWrap.has(g)); assertFalse("X isn't offered", back in words())
        assertTrue("search still is", rule.onAllNodes(androidx.compose.ui.test.hasTestTag("search-hint"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        bus(Button.X); settle(600); picture("carousel-x"); assertFalse("nor does it turn", CarouselMode.turned); secret("carousel after X")
        a(); settle(1700); assertTrue("opened, X is there", back in words()); assertTrue("and the name", g.title in words())
        bus(Button.X); settle(600); assertTrue(CarouselMode.turned); CarouselMode.turned = false
    }

    /** Recently added on the Shelf, some of its first games new. */
    private fun added(new: (Int) -> Boolean, one: Boolean = false): List<Game> {
        begin { it.copy(homeLayout = "shelves", gameViews = mapOf("shelves" to "shelf")) }
        if (one) ScreenRoles.hasBottom = false
        val list = io.github.zahakj.tandem.Collections.recentlyAdded()
        Nav.route = Route.Collection("added"); FocusMemory.remember(Nav.route.key, list[0].key)
        show(); settle(1800); wrap(*list.take(12).filterIndexed { i, _ -> new(i) }.toTypedArray()); settle(900)
        assertEquals(list[0].key, lit()?.key)
        return list
    }

    /** Opens the Y menu and goes down to the row [id]. */
    private fun menuTo(id: String) {
        val at = "menu:${lit()!!.key}:main"
        bus(Button.Y); settle(900); if (Nav.menuFor == null) { rule.runOnUiThread { Nav.openMenu(lit()!!) }; settle(900) }
        for (i in 1..14) { if (FocusMemory.get(at) == id) return; key(KeyEvent.KEYCODE_DPAD_DOWN); settle(200) }
        throw AssertionError("never on $id: ${FocusMemory.get(at)} in ${words(LIFT_CARD_TAG)}")
    }

    /** Y, Unwrap all on a shelf: the highlight stays on its game, and every present in sight opens in a wave from there. */
    private fun shelfAll(name: String, one: Boolean) {
        val list = added({ true }, one); forward(); settle(900); val mine = list[1]; assertEquals(mine.key, lit()?.key)
        menuTo("unwrapall"); val told = given(); picture("$name-menu")
        val rows = words(LIFT_CARD_TAG); val at = HashMap<String, Int>(); var most = 0
        a()
        for (f in 0 until 90) {
            settle(16); picture("$name/%03d".format(f))
            assertEquals("frame $f: the highlight stays", mine.title, lit()?.title)
            words(LIFT_CARD_TAG).let { if (it.isNotEmpty()) assertEquals("frame $f: the menu keeps its rows", rows, it) }
            val going = list.take(12).filter { (NewWrap.openingOf(it.key)?.ms ?: 0f) > 0f }
            most = maxOf(most, going.size); for (g in going) at.putIfAbsent(g.key, f)
        }
        note("wrap $name: ${at.size} opened, first frames ${at.values.sorted()}, $most at once")
        assertTrue("a wave, ${at.values}", at.size >= 6 && at.values.toSet().size >= 4); assertEquals("it begins here", at.values.min(), at[mine.key])
        assertEquals("the menu gives away", emptyList<String>(), told)
        for (g in list) assertNull(g.title, NewWrap.openingOf(g.key)); assertEquals(0, starts())
    }
    @Test fun allOnTheShelf() = shelfAll("shelf-all", false)
    @Test fun allOnTheShelfOneScreen() = shelfAll("shelf-all-one", true)

    /** The button held along a shelf with presents and games among them: each picture is made once, and there for the way back. */
    @Test fun shelfStepsMakeNothing() {
        added({ it % 3 == 1 }); settle(600)
        fun along(k: Int): Int { val was = GiftPictures.drawn; repeat(11) { key(k); settle(96) }; settle(500); return GiftPictures.drawn - was }
        // Twice first: one left before its picture was done asks for it the next time.
        val both = { along(KeyEvent.KEYCODE_DPAD_RIGHT) + along(KeyEvent.KEYCODE_DPAD_LEFT) }; val there = both(); val back = both(); val again = both()
        note("wrap shelf steps: $there pictures there and back, $back the second time, $again the third, ${GiftPictures.bytes / 1024} KB")
        assertTrue("$back more the second time", back <= 2); assertEquals("made anew the third time", 0, again)
    }

    /** Hide, from the Y menu: as it closes its row still says what was pressed. */
    @Test fun menuKeepsItsWords() {
        page("grid"); forward(); settle(500); menuTo("hide")
        val rows = words(LIFT_CARD_TAG); a(); var seen = 0
        for (f in 0 until 20) { settle(16); picture("hide/%03d".format(f)); words(LIFT_CARD_TAG).let { if (it.isNotEmpty()) { seen++; assertEquals("frame $f", rows, it) } } }
        assertTrue("it was seen closing", seen > 0)
    }

    /** What the switch does, on the Studio's stage. */
    @Test fun onTheStage() {
        begin { it.copy(homeLayout = "shelves") }; show(low = Glass(960, 836, 1.74f)); settle(1500)
        rule.runOnUiThread { Studio.show(tab = Studio.Tab.Tune, knob = "Wrap new games") }; settle(2500); picture("studio-on")
        rule.runOnUiThread { Studio.close() }; settle(500)
    }

    @Test fun homeGrid() = home("grid", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A))
    @Test fun homeOneRow() = home("grid", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A), "onerow") { it.copy(gridScroll = "horizontal", gridRows = 1, oneRow = io.github.zahakj.tandem.data.OneRow.SHOWCASE) }
    @Test fun homeSpotlight() = home("spotlight")
    @Test fun homeStage() = home("stage")
    @Test fun homeCarousel() = home("carousel")
    @Test fun homeConsole() = home("console", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_RIGHT))
    @Test fun homeOrbit() = home("orbit", listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP))
    @Test fun homePrism() = home("prism", listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_DOWN))
    @Test fun homeList() = home("list")

    /** The presents at true size on dark and light looks, every shape, and a page of them that are open beside them. */
    @Test fun collection() {
        begin { it }
        val some = Libraries.all!!.flatMap { it.games.take(4) }
        wrap(*some.toTypedArray())
        for (theme in listOf("", "light")) {
            if (theme.isNotEmpty()) Themes.all.firstOrNull { !it.dark }?.let { t -> Store.updateSettings { it.copy(look = it.look.copy(theme = t.id)) } }
            rule.activity.runOnUiThread { rule.activity.setContent { CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) { Themes.Driver(); TandemTheme { Sheet(some) } } } }
            settle(1500); picture("collection${if (theme.isEmpty()) "" else "-$theme"}")
        }
        // What they cost: drawn once, whoever scrolls.
        val drawn = GiftPictures.drawn; val held = GiftPictures.bytes
        settle(800); assertEquals("nothing is drawn again", drawn, GiftPictures.drawn)
        note("wrap cost: ${some.size} kinds drawn in $drawn pictures, ${held / 1024} KB held")
        val g = Gift.papers(androidx.compose.ui.graphics.Color(0xFF8061C2), androidx.compose.ui.graphics.Color(0xFF55CCAA), true)
        for ((w, h) in listOf(180 to 180, 300 to 400, 960 to 540)) { GiftPaper.picture(4, 4) { }; val t = System.nanoTime(); for (x in g) { GiftPictures.makeWhole(x, w, h) }; val u = System.nanoTime(); for (x in g) GiftPictures.makeParts(x, w, h); note("wrap cost: ${w}x$h whole ${(u - t) / 4_000_000f} ms, parts ${(System.nanoTime() - u) / 4_000_000f} ms") }
        rule.activity.runOnUiThread { rule.activity.setContent { } }; settle(200)
        assertEquals("given back", 0, GiftPictures.bytes)
    }

    @Composable
    private fun Sheet(some: List<Game>) = Column(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        @Composable fun tile(g: Game, w: Int, h: Int, wraps: Boolean = true) = Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(12.dp))) { GameCover(g, fill = true, wraps = wraps) }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { tile(some[0], 120, 168, false); for (i in 0..4) tile(some[i], 120, 168) }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { tile(some[9], 210, 118, false); for (i in 9..10) tile(some[i], 210, 118); tile(some[11], 100, 118) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (i in some.indices.take(10)) tile(some[i], 64, 64, i % 4 != 0) }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { tile(some[12], 420, 236); Box(Modifier.width(26.dp).height(236.dp)) { WrapSpine(some[2]) }; Box(Modifier.width(40.dp).height(236.dp)) { WrapSpine(some[7]) }; tile(some[6], 170, 236) }
    }
}
