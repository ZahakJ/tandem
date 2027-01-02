package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.Stage
import io.github.zahakj.tandem.ui.ShopConnect.Page
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * The Shop (ShopScreen.kt) and what goes with it, over a made-up folder on a PC that a small server here really
 * serves: the page, a system, a search, Get, the downloads, connecting, the settings, and PC games in the home
 * layouts, at the Thor's two screens. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ShopShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private class Spec(val sys: String, val title: String, val kb: Int, val sky: Long, val glow: Long, val year: Int, val genre: String)

    private var specs = listOf(
        Spec("snes", "Star Drift", 1500, 0xFF23306E, 0xFFFFB86B, 1994, "Shooter"), Spec("snes", "Lantern Keep", 2000, 0xFF3A1F55, 0xFFFF8FA3, 1995, "Adventure"),
        Spec("snes", "Marble Garden", 900, 0xFF1D5B4F, 0xFFF6E27F, 1992, "Puzzle"), Spec("gba", "Coral Quest", 7000, 0xFF0F4C75, 0xFF7FE7DC, 2003, "Adventure"),
        Spec("gba", "Owl Night", 8000, 0xFF2B2350, 0xFFB5A8FF, 2004, "Platform"), Spec("gba", "Paper Sky", 4000, 0xFF7A3B69, 0xFFFFD1A9, 2002, "Role-playing"),
        Spec("gb", "Tiny Tides", 60, 0xFF20504F, 0xFFCDEB8B, 1991, "Puzzle"), Spec("gb", "Cloud Post", 120, 0xFF35507A, 0xFFF9C6D7, 1993, "Platform"),
        Spec("nes", "Brick Harbor", 40, 0xFF6B2D2D, 0xFFFFC773, 1988, "Action"), Spec("nes", "Moon Miner", 200, 0xFF23284D, 0xFFE0E6FF, 1989, "Action"),
        Spec("snes", "Signal Peak", 3000, 0xFF274B3A, 0xFFFF9E6D, 1996, "Racing"), Spec("gba", "Velvet Run", 5000, 0xFF55203C, 0xFFFFA0C5, 2005, "Racing"),
    )
    private lateinit var pc: FakePc
    /** Covers in the shape of each system's own boxes. */
    private var shaped = false
    /** Systems whose drive is unplugged. */
    @Volatile private var gone = emptySet<String>()
    /** Puts the PC's games in the library, as a scan does. A scan an earlier test left half way never ends here (its messages are dropped with that test), so none is waited for. */
    private var blend: () -> Unit = {}

    @org.junit.Before fun begin() { Store.init(ctx); still(false) }
    /**
     * What a window writes as it goes (a popup's own closing, the last thing told apart) is handed on by a message on
     * the main thread, and Robolectric drops its messages between tests. Compose waits for that one for good, and no
     * later test in this process would come to rest: the wait is taken up again before each.
     */
    @get:org.junit.Rule(order = -5) val loose = object : org.junit.rules.ExternalResource() {
        override fun before() {
            val main = Class.forName("androidx.compose.ui.platform.AndroidUiDispatcher").getDeclaredField("Main\$delegate").apply { isAccessible = true }.get(null) as Lazy<*>
            val to = (main.value as kotlin.coroutines.CoroutineContext)[kotlin.coroutines.ContinuationInterceptor] as kotlinx.coroutines.CoroutineDispatcher
            for (n in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) to.javaClass.getDeclaredField(n).apply { isAccessible = true }.setBoolean(to, false)
            to.dispatch(kotlin.coroutines.EmptyCoroutineContext) {}
            ShadowLooper.idleMainLooper()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
    }
    @After fun over() {
        ShopConnect.wifi = io.github.zahakj.tandem.remote.HomeWifi::of; HomeFirewall.os = HomeFirewall.Os.Windows; HomeFirewall.distro = 0
        PcGames.pauseAll(); PcGames.disconnect(); ShadowLooper.idleMainLooper()
        if (::pc.isInitialized) pc.close()
        FocusMemory.forget(ShopUi.route.key); TextEntry.request = null; ShopConnect.close(); ShopGet.close(); Confirm.request = null; Nav.route = Route.Home
        ShopUi.query = ""; ShopUi.system = null; ShopUi.filter = ShopUi.Filter.All
        Store.updateSettings { it.copy(look = Look()) }
        Library.romsDir.deleteRecursively()
        // The PC gone, the library is read again, on threads of its own. What it writes is told to Compose by a message on the
        // main thread: come as the test ends, that is lost, and no later test in this process ever comes to rest.
        val scan = LibraryScan::class.java.getDeclaredField("runner").apply { isAccessible = true }.get(LibraryScan) as ScanRunner
        for (i in 1..400) { ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); if (!scan.running) break; Thread.sleep(10) }
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper()
    }

    private fun until(what: () -> Boolean) { repeat(500) { ShadowLooper.idleMainLooper(); if (what()) return; Thread.sleep(50) }; error("never came") }

    /** Connects to a folder of [specs]; the first [here] of them are on this device too. */
    internal fun connect(here: Int = 2, pace: Long = 0, art: Boolean = true) {
        Store.init(ctx)
        val files = specs.associate { "${it.sys}/${it.title}.${mapOf("snes" to "sfc", "gba" to "gba", "gb" to "gb", "nes" to "nes").getValue(it.sys)}" to ByteArray(it.kb * 1024) }
        gone = emptySet()
        pc = FakePc { a -> FakePc.folder(files.filterKeys { it.substringBefore('/') !in gone })(a).let { if (a.method == "GET" && pace > 0) FakePc.Say(it.status, it.body, it.headers, pace = pace) else it } }
        Library.romsDir.mkdirs()
        val all = Platforms.all(ctx)
        val local = files.keys.take(here).map { path -> val p = all.first { it.id == path.substringBefore('/') }; Game(p, File(Library.romsDir, path).apply { parentFile!!.mkdirs(); writeBytes(files.getValue(path)) }, path.substringAfter('/').substringBeforeLast('.'), null) }
        val libs = local.groupBy { it.platform }.map { (p, g) -> PlatformLibrary(p, g, ArtIndex(listOf(p.id), true, emptyList())) }
        Libraries.all = libs
        PcGames.init(ctx)
        PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${pc.port}", "tandem", "x", name = "127.0.0.1", lookUp = false))
        blend = { Libraries.all = PcGames.blend(libs, all, false, listOf(Library.romsDir)) }
        until { !PcGames.looking && PcGames.syncedAt > 0 }
        blend()
        until { PcGames.games.values.sumOf { it.size } == specs.size }
        if (art) Store.updateAll(Libraries.games.associate { g ->
            val s = specs.first { it.title == g.title }
            val t = ShotArt.Tint(s.sky.toInt(), s.glow.toInt())
            val slug = s.title.replace(' ', '-')
            // The box as its system's really is: wide for SNES, square for GBA and Game Boy, tall for NES.
            val (bw, bh) = if (!shaped) 500 to 700 else when (s.sys) { "snes" -> 700 to 500; "nes" -> 500 to 700; else -> 600 to 600 }
            val box = ShotArt.draw(File(dir, "art/shop/$slug-box${if (shaped) "-shaped" else ""}.png"), bw, bh, ShotArt.Kind.Box, t, s.title.uppercase(), s.kb)
            val hero = ShotArt.draw(File(dir, "art/shop/$slug-key.png"), 1280, 720, ShotArt.Kind.Key, t, s.title.uppercase(), s.kb)
            g.key to { m: GameMeta -> m.copy(box = box, hero = hero, year = s.year, genres = listOf(s.genre), description = "A short trip through ${s.title}, made up for this picture.") }
        })
    }

    private fun shoot(name: String, tag: String = "en", look: (Look) -> Look = { it }, act: () -> Unit = {}, screen: @androidx.compose.runtime.Composable () -> Unit) {
        Lang.choose(tag)
        loader()
        Store.updateSettings { it.copy(look = look(it.look)) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) { screen(); ShopConnectOverlay(); ShopGetOverlay(); ConfirmOverlay(); TextEntryOverlay() } }
            }
        }
        fun settle() { var quiet = 0; for (i in 0 until 60) { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); Thread.sleep(80); quiet = if (loading.get() <= 0) quiet + 1 else 0; if (i >= 12 && quiet >= 4) break } }
        settle(); act(); settle()
        snap(name)
    }

    private fun snap(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        // A hardware copy of the window: a software Canvas can't draw the cards' shadow layers.
        val done = java.util.concurrent.CountDownLatch(1)
        android.view.PixelCopy.request(rule.activity.window, bmp, { done.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        ShadowLooper.idleMainLooper()
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val loading = java.util.concurrent.atomic.AtomicInteger()

    /** Pictures without a fade (the clock stands still here), and known to be done. */
    private fun loader() = coil.Coil.setImageLoader(
        coil.ImageLoader.Builder(ctx).components { add(NoFadeShop) }.allowHardware(false).eventListener(object : coil.EventListener {
            override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
            override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
            override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
            override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
        }).build(),
    )

    private fun page(name: String, id: String = ShopUi.ID, tag: String = "en", look: (Look) -> Look = { it }, act: () -> Unit = {}) {
        Nav.route = Route.Tool(id)
        shoot(name, tag, look, act) { Box(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { ToolScreen(Route.Tool(id)) }; TopBar() } }
    }

    /** Titles no other shot gives a cover, so the page shows how games without one look. */
    private val plain = listOf(
        Spec("snes", "Slow River", 1500, 0, 0, 0, ""), Spec("gba", "Amber Coast", 7000, 0, 0, 0, ""), Spec("gba", "The Extraordinarily Long Voyage", 8000, 0, 0, 0, ""), Spec("gba", "Kite Harbour", 4000, 0, 0, 0, ""),
        Spec("gb", "Tiny Orchard", 60, 0, 0, 0, ""), Spec("nes", "Copper Lamp", 200, 0, 0, 0, ""), Spec("nes", "Night Baker", 40, 0, 0, 0, ""), Spec("snes", "Glasshouse", 900, 0, 0, 0, ""),
    )
    private fun bare(pace: Long = 0) { specs = plain; connect(pace = pace, art = false) }
    @Test fun shopPlain() { bare(); page("shop-plain-en") }
    @Test fun shopPlainLight() { bare(); page("shop-plain-light-en", look = { it.copy(theme = "paper") }) }
    @Test fun downloadsPlain() { bare(200); fill(listOf("The Extraordinarily Long Voyage", "Kite Harbour", "Tiny Orchard", "Glasshouse"), "Kite Harbour"); page("shop-downloads-plain-en", ShopUi.DOWNLOADS) }

    /** The keyboard for the address, opened as the form does. */
    @Test fun address() = guide("shop-address-en") { to(Page.Find); ShopConnect.typeAddress() }

    /** The home's settling, not its start, is what lets the Shop read its list; and the device is kept awake only while bytes come. */
    @Test fun awakeOnlyWhileItComes() {
        connect(pace = 200)
        fun awake() = PcGames::class.java.getDeclaredField("awake").apply { isAccessible = true }
        awake().set(PcGames, false)
        (StartFlow::class.java.getDeclaredField("late").apply { isAccessible = true }.get(StartFlow) as Runnable).run()
        org.junit.Assert.assertTrue(awake().get(PcGames) as Boolean)

        val held = Class.forName("io.github.zahakj.tandem.remote.Awake").let { c -> val o = c.getField("INSTANCE").get(null); c.getMethod("letGo").invoke(o); { c.getMethod("getHeld").invoke(o) as Boolean } }
        // The clock stands still here: the ticks that hold it and let go need it moved (the last picture's were dropped with its clock).
        fun soon(what: () -> Boolean) = until { ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); what() }
        org.junit.Assert.assertFalse(held())
        PcGames.get(PcGames.offer(remote("Coral Quest")))
        soon { PcGames.jobs.any { PcGames.gotOf(it) > 500_000 } }
        org.junit.Assert.assertTrue("held while it comes", held())
        PcGames.pauseAll()
        soon { !held() }
        PcGames.resumeAll()
        soon { held() }
        soon { PcGames.jobs.none { it.open } }
        soon { !held() }
        org.junit.Assert.assertEquals(Stage.Done, PcGames.jobs.single().stage)
    }

    @Test fun shop() { connect(); page("shop-en") }
    /** A game fetched from the PC has the PC's own key: wrapped here, the shop still shows what it is. Beside it, for comparison, its cover at home. */
    private fun fetched(name: String, screen: @androidx.compose.runtime.Composable () -> Unit) {
        connect(); val mine = Libraries.games.first { it.remote == null }
        Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }
        try {
            NewWrap.arrived(ctx, Libraries.all!!, setOf("one that was there"), emptySet())
            org.junit.Assert.assertTrue("wrapped", NewWrap.has(mine)); org.junit.Assert.assertTrue("the PC's own too", PcGames.games.values.flatten().any { it.key == mine.key && NewWrap.has(it) })
            shoot(name) { screen(); Box(Modifier.size(48.dp)) { GameArt(mine) } }
            fun said(s: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(s), useUnmergedTree = true).fetchSemanticsNodes().size
            org.junit.Assert.assertEquals("only the one at home is a present", 1, said(ctx.getString(io.github.zahakj.tandem.R.string.tune_wrap_waits)))
            org.junit.Assert.assertTrue("the shop shows it", said(mine.title) > 0)
        } finally { Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }; NewWrap.arrived(ctx, emptyList(), emptySet(), emptySet()) }
    }
    @Test fun fetchedInTheShop() { Nav.route = ShopUi.route; fetched("shop-fetched") { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { ShopScreen() } } }
    @Test fun fetchedOnThePanel() = fetched("shop-fetched-panel") { Box(Modifier.fillMaxSize().padding(60.dp)) { ShopPanel(Legible.of(Themes.live, floor = 0.86f), ctx) } }

    @Test fun shopArabic() { connect(); page("shop-ar", tag = "ar") }
    @Test fun shopJapanese() { connect(); page("shop-ja", tag = "ja") }
    @Test fun shopLight() { connect(); page("shop-light-en", look = { it.copy(theme = "paper") }) }
    @Test fun shopSystem() { connect(); ShopUi.system = "snes"; page("shop-system-en") }
    @Test fun shopSearch() { connect(); ShopUi.query = "lantern"; page("shop-search-en") }
    @Test fun shopNothingFound() { connect(); ShopUi.query = "zzz"; page("shop-search-none-en") }
    @Test fun shopAway() { connect(); pc.close(); PcGames.look(force = true); until { !PcGames.looking }; page("shop-away-en") }
    /** The PC answers and a drive of its is gone: its games stay, dimmed, and one chip says so. */
    private fun lost(tag: String) {
        connect(here = 0); gone = setOf("gba", "snes"); PcGames.look(force = true); until { blend(); !PcGames.looking && PcGames.lost > 0 }
        org.junit.Assert.assertEquals(specs.size, PcGames.games.values.sumOf { it.size })
        page("shop-lost-$tag", tag = tag)
    }
    /** The list hasn't noticed yet: the popup of the game says it, and one that was deleted isn't offered at all. */
    private fun lostGet(tag: String) {
        connect(here = 0); gone = setOf("gba", "snes")
        page("shop-get-lost-$tag", tag = tag, act = { ShopGet.ask(remote("Coral Quest")); until { ShopGet.asked?.offer != null || ShopGet.asked?.problem != null } })
        org.junit.Assert.assertEquals(true, ShopGet.asked?.offer?.lost)
        // And the list knows from then on, though no folder's date said so.
        until { blend(); PcGames.lost > 0 }
    }
    @Test fun shopLostGet() = lostGet("en")
    @Test fun shopLostGetArabic() = lostGet("ar")
    @Test fun shopLost() = lost("en")
    @Test fun shopLostArabic() = lost("ar")
    @Test fun shopLostRemove() = lostAsk("en")
    @Test fun shopLostRemoveArabic() = lostAsk("ar")
    private fun lostAsk(tag: String) {
        connect(here = 0); gone = setOf("gba", "snes"); PcGames.look(force = true); until { blend(); !PcGames.looking && PcGames.lost > 0 }
        page("shop-lost-ask-$tag", tag = tag, act = { val n = PcGames.lost; Confirm.ask({ Tx.s(R.string.shop_lost_title) }, { Tx.p(R.plurals.shop_lost_detail, n) }, { Tx.s(R.string.shop_lost_remove) }) { PcGames.letGo() } })
        PcGames.letGo(); until { blend(); PcGames.lost == 0 && PcGames.games.values.sumOf { it.size } == specs.count { it.sys !in gone } }
    }
    @Test fun shopOff() { Store.init(ctx); PcGames.init(ctx); page("shop-off-en") }

    /** Boxes of every shape: none is cut on its tile, nor by the mark in its corner. */
    private fun shapes(tag: String) { shaped = true; connect(); page("shop-shapes-$tag", tag = tag) }
    @Test fun shopShapes() = shapes("en")
    @Test fun shopShapesArabic() = shapes("ar")
    @Test fun shopShapesSystem() { shaped = true; connect(); ShopUi.system = "snes"; page("shop-shapes-system-en") }
    /** The Case view of a system whose games are on the PC. */
    private fun case(sys: String) { shaped = true; connect(); Nav.route = Route.System(sys); shoot("shop-case-$sys-en", look = { it.withView("case") }) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen(Route.System(sys)) } } }
    @Test fun caseSnes() = case("snes")
    @Test fun caseGba() = case("gba")
    @Test fun caseNes() = case("nes")
    /** Nothing but its box, tall, on a wide label; and games with no picture at all. */
    @Test fun caseBoxOnly() { connect(); Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(hero = null) } }); caseOf("shop-case-box-en", "gba") }
    @Test fun casePlain() { bare(); caseOf("shop-case-plain-en", "gba") }
    private fun caseOf(name: String, sys: String) { Nav.route = Route.System(sys); shoot(name, look = { it.withView("case") }) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen(Route.System(sys)) } } }
    @Test fun caseTall() { connect(); Nav.route = Route.System("snes"); shoot("shop-case-tall-en", look = { it.withView("case") }) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen(Route.System("snes")) } } }
    /** The Shop's card on the bottom screen, while its button in the bar is highlighted. */
    private fun bar(name: String, tag: String, busy: Boolean = false) {
        shaped = true
        if (busy) queue() else connect()
        shoot(name, tag) { SystemBarPreview(ShopUi.ID) }
    }
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi") @Test fun barCard() = bar("shop-bar-en", "en")
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi") @Test fun barCardArabic() = bar("shop-bar-ar", "ar")
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi") @Test fun barCardBusy() = bar("shop-bar-busy-en", "en", true)
    @Test fun barCardWide() = bar("shop-bar-wide-en", "en")

    private fun ask(name: String, tag: String = "en") {
        connect(); page(name, tag = tag, act = { ShopGet.ask(remote("Coral Quest")); until { ShopGet.asked?.offer != null } })
        // Cancel was alone while the PC was asked: A must still get the game.
        org.junit.Assert.assertEquals("yes", FocusMemory.get(ShopGet.ROUTE))
    }
    private fun remote(title: String) = PcGames.games.values.flatten().first { it.title == title }
    @Test fun get() = ask("shop-get-en")
    @Test fun getArabic() = ask("shop-get-ar", "ar")
    @Test fun getAway() { connect(); val g = remote("Coral Quest"); pc.close(); page("shop-get-away-en", act = { ShopGet.ask(g); until { ShopGet.asked?.problem != null || ShopGet.asked?.offer != null } }) }

    /** The menu opened just as a download finishes: it plays the game that has come, and doesn't offer it again. */
    @Test fun menuOfOneJustCome() {
        connect()
        val g = remote("Coral Quest")
        shoot("shop-menu-come-en", act = {
            Nav.menuFor = g
            until { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); says(R.string.shop_menu_get) }
            org.junit.Assert.assertFalse(says(R.string.menus_game_play))
            val here = Game(g.platform, File(Library.romsDir, "${g.platform.id}/${g.file.name}").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(16)) }, g.stem, null)
            Libraries.all = Libraries.all.orEmpty().map { l -> if (l.platform.id == g.platform.id) PlatformLibrary(l.platform, l.games.filter { it.key != g.key } + here, l.art) else l }
        }) { GameMenu() }
        org.junit.Assert.assertTrue(says(R.string.menus_game_play))
        org.junit.Assert.assertFalse(says(R.string.shop_menu_get))
        Nav.menuFor = null
    }
    private fun says(id: Int) = rule.onAllNodesWithText(Tx.s(id)).fetchSemanticsNodes().isNotEmpty()

    /** A control of the page highlighted: the other screen's A is the control's, not the last game's. */
    @Test fun hintOfAControl() {
        connect()
        page("shop-control-en", act = { FocusMemory.remember(ShopUi.route.key, "chip:Pc"); Nav.focusTick++ })
        val s = Selection.current as Selected.Setting
        org.junit.Assert.assertEquals(Tx.s(R.string.shop_filter_pc) to Tx.s(R.string.common_choose), s.title to s.action)
    }

    /** Private mode says so on every game, rather than that the PC is away. */
    @Test fun privateMode() {
        connect()
        val g = remote("Coral Quest")
        PcGames::class.java.getDeclaredMethod("setReach", Reach::class.java).apply { isAccessible = true }.invoke(PcGames, Reach.Private)
        page("shop-private-en")
        org.junit.Assert.assertEquals(Tx.s(R.string.shop_private_title), ShopWords.state(g))
    }

    /** A setting switched while it is highlighted: the other screen says the new value. */
    @Test fun settingFollows() {
        Store.init(ctx)
        val on = androidx.compose.runtime.mutableStateOf(false)
        fun said() = (Selection.current as? Selected.Setting)?.value
        shoot("setting-follows-en", act = {
            until { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); said() == Tx.s(R.string.common_off) }
            on.value = true
        }) { SettingsLayout("t", listOf(SettingSection("Group", rows = listOf(toggle("Switch", Glyph.Shield, Palette.Mint, "Help", on.value) { })))) }
        org.junit.Assert.assertEquals(Tx.s(R.string.common_on), said())
    }

    private fun queue() {
        connect(pace = 200)
        fill(listOf("Coral Quest", "Owl Night", "Paper Sky", "Marble Garden"), "Owl Night")
    }
    private fun fill(titles: List<String>, paused: String) {
        for (t in titles) PcGames.get(PcGames.offer(remote(t)))
        PcGames.pause(PcGames.jobs.let { until { PcGames.jobs.size == 4 }; PcGames.jobs.first { it.title == paused } })
        until { PcGames.jobs.any { it.stage == Stage.Running && PcGames.gotOf(it) > 1_500_000 } }
    }
    @Test fun downloads() { queue(); page("shop-downloads-en", ShopUi.DOWNLOADS) }
    @Test fun downloadsArabic() { queue(); page("shop-downloads-ar", ShopUi.DOWNLOADS, "ar") }
    @Test fun downloadsEmpty() { connect(); page("shop-downloads-empty-en", ShopUi.DOWNLOADS) }
    @Test fun shopWhileComing() { queue(); page("shop-coming-en") }

    // --- Connecting ---------------------------------------------------------------------------------------------------

    private fun guide(name: String, tag: String = "en", act: () -> Unit = {}) {
        Store.init(ctx); PcGames.init(ctx)
        ShopConnect.wifi = { null }
        Nav.route = ShopUi.route
        shoot(name, tag, act = { ShopConnect.open(); act() }) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { ToolScreen(Route.Tool(ShopUi.ID)) }; TopBar() }
    }
    private fun still(on: Boolean) = Store.updateSettings { it.copy(reduceMotion = on) }
    /** Walks to [p] with the buttons a person has. */
    private fun to(p: Page) {
        if (p == Page.Romm || p == Page.Other || p == Page.Code) ShopConnect.choose(PcConfig.ROMM) else if (p != Page.Kind) ShopConnect.choose(PcConfig.FOLDER)
        if (p == Page.Other) ShopConnect.other()
        if (p == Page.Names) { ShopConnect.next(); ShopConnect.next(); ShopConnect.names() }
        while (ShopConnect.page != p) { val was = ShopConnect.page; ShopConnect.next(); if (ShopConnect.page == was) error("stuck on $was") }
    }
    private fun ticks(n: Int = 4) = repeat(n) { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
    /** Waits with the screen's clock and the main thread's both going. */
    private fun soon(what: () -> Boolean) = until { ticks(1); what() }
    private fun put(name: String, v: Any?) {
        @Suppress("UNCHECKED_CAST")
        (ShopConnect::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(ShopConnect) as androidx.compose.runtime.MutableState<Any?>).value = v
    }

    /** With Reduce motion on, the panel is there all the same. */
    @Test fun guideStill() {
        guide("shop-guide-still-en") { still(true); to(Page.Program) }
        val shot = android.graphics.BitmapFactory.decodeFile(File(dir, "shop-guide-still-en.png").path)
        org.junit.Assert.assertEquals(Palette.Card.toArgb(), shot.getPixel(shot.width / 2, shot.height * 9 / 10))
    }
    @Test fun guideKind() = both("shop-guide-1-kind") {}
    @Test fun guideProgram() = both("shop-guide-2-program") { to(Page.Program) }
    @Test fun guideFolders() = both("shop-guide-3-folders") { to(Page.Folders) }
    @Test fun guideCommand() = both("shop-guide-4-command") { to(Page.Command) }
    @Test fun guideNames() = both("shop-guide-4b-names") { to(Page.Names) }
    @Test fun guideFind() = both("shop-guide-5-find") { ShopConnect.wifi = { home(null) }; to(Page.Find) }
    @Test fun guideFound() = both("shop-guide-5b-found") { ShopConnect.wifi = { home(null) }; to(Page.Find); ticks(2); put("found", listOf("192.168.1.20")); FocusMemory.remember(ShopConnect.route(Page.Find), "pc:192.168.1.20"); Nav.focusTick++ }
    @Test fun guideNoWifi() = both("shop-guide-5c-nowifi") { to(Page.Find) }
    @Test fun guideWindows() = both("shop-guide-6-windows") { to(Page.Find); HomeFirewall.os = HomeFirewall.Os.Windows; ShopConnect.missing() }
    @Test fun guideMac() = both("shop-guide-6b-mac") { to(Page.Find); HomeFirewall.os = HomeFirewall.Os.Mac; ShopConnect.missing() }
    @Test fun guideLinux() = both("shop-guide-6c-linux") { to(Page.Find); HomeFirewall.os = HomeFirewall.Os.Linux; ShopConnect.missing() }
    @Test fun guideFedora() = both("shop-guide-6d-fedora") { to(Page.Find); HomeFirewall.os = HomeFirewall.Os.Linux; HomeFirewall.distro = 1; ShopConnect.missing() }
    @Test fun guideNixos() = both("shop-guide-6e-nixos") { to(Page.Find); HomeFirewall.os = HomeFirewall.Os.Linux; HomeFirewall.distro = 2; ShopConnect.missing() }
    @Test fun guideRomm() = both("shop-guide-7-romm") { to(Page.Romm) }
    @Test fun guideOther() = both("shop-guide-7b-other") { to(Page.Other) }
    @Test fun guideCode() = both("shop-guide-8-code") { to(Page.Romm); put("code", Triple("http://192.168.1.20:8080/pair/device", "http://192.168.1.20:8080/pair/device?user_code=ABCD2345", "ABCD2345")); put("page", Page.Code) }
    @Test fun guideAsking() = both("shop-guide-9-asking") { to(Page.Romm); put("page", Page.Asking) }

    /** One picture in English and one in Arabic of the same page. */
    private fun both(name: String, act: () -> Unit) { guide("$name-en", "en", act); again("$name-ar", "ar") }
    /** The page as it stands, in another language. */
    private fun again(name: String, tag: String) { rule.runOnUiThread { Lang.choose(tag) }; ticks(6); snap(name) }

    /** A home whose every address is nobody but [pc], at 192.168.1.20. */
    private fun home(pc: FakePc?, tried: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList()) = io.github.zahakj.tandem.remote.HomeWifi(java.net.InetAddress.getByName("192.168.1.30"), 24) {
        object : java.net.Socket() {
            override fun connect(endpoint: java.net.SocketAddress, timeout: Int) {
                val to = endpoint as java.net.InetSocketAddress
                tried += to.address.hostAddress!!
                if (pc == null) Thread.sleep(400)
                if (pc == null || to.address.hostAddress != "192.168.1.20") throw java.io.IOException("nobody")
                super.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), pc.port), timeout)
            }
        }
    }

    /** The whole way: found on the Wi-Fi, picked, warned, refused, the command again, connected, and on to a game to get. */
    @Test fun guideAllTheWay() = way("en")
    @Test fun guideAllTheWayArabic() = way("ar")
    private fun way(tag: String) {
        Store.init(ctx); PcGames.init(ctx); Libraries.all = emptyList()
        Library.romsDir.mkdirs()
        val files = specs.associate { "${it.sys}/${it.title}.${mapOf("snes" to "sfc", "gba" to "gba", "gb" to "gb", "nes" to "nes").getValue(it.sys)}" to ByteArray(64) }
        var auth = "nobody"
        pc = FakePc { a -> FakePc.folder(files, auth)(a) }
        val tried = java.util.concurrent.CopyOnWriteArrayList<String>()
        ShopConnect.wifi = { home(pc, tried) }
        Nav.route = ShopUi.route
        shoot("shop-guide-way-denied-$tag", tag, act = {
            ShopConnect.open(); to(Page.Command)
            org.junit.Assert.assertEquals("nothing is looked for before its page", 0, tried.size)
            val (_, words) = ShopConnect.words()
            val password = words.substringAfter("--pass ")
            ShopConnect.next()
            soon { ShopConnect.found.isNotEmpty() }
            org.junit.Assert.assertEquals(listOf("192.168.1.20"), ShopConnect.found)
            org.junit.Assert.assertTrue(pc.asked.all { it.method == "OPTIONS" && "authorization" !in it.headers })
            org.junit.Assert.assertEquals("pc:192.168.1.20", FocusMemory.get(ShopConnect.route(Page.Find)))
            // The address found stands for this computer's own from here on.
            put("port", pc.port); put("found", listOf("127.0.0.1"))
            ShopConnect.pick("127.0.0.1")
            org.junit.Assert.assertNotNull("warned first", Confirm.request)
            org.junit.Assert.assertTrue("and nothing sent before", pc.asked.none { "authorization" in it.headers })
            Confirm.request!!.action(); Confirm.request = null
            soon { ShopConnect.page == Page.Trouble }
            org.junit.Assert.assertFalse("nothing kept of a PC that refused", PcGames.on)
            auth = io.github.zahakj.tandem.remote.Wire.basic("tandem", password)
        }) { Box(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { ToolScreen(Route.Tool(ShopUi.ID)) }; TopBar() } }
        rule.runOnUiThread { ShopConnect.problem!!.run() }
        org.junit.Assert.assertEquals(Page.Command, ShopConnect.page)
        rule.runOnUiThread { ShopConnect.next(); ShopConnect.pick("127.0.0.1") }
        soon { ShopConnect.page == Page.Done }
        PcGames.update { it.copy(lookUp = false) }
        rule.runOnUiThread { Libraries.all = PcGames.blend(emptyList(), Platforms.all(ctx), false, listOf(Library.romsDir)) }
        soon { !PcGames.looking && PcGames.syncedAt > 0 }
        rule.runOnUiThread { Libraries.all = PcGames.blend(emptyList(), Platforms.all(ctx), false, listOf(Library.romsDir)) }
        soon { PcGames.games.values.sumOf { it.size } == specs.size }
        snap("shop-guide-10-done-$tag")
        rule.runOnUiThread { ShopConnect.shop() }
        soon { FocusMemory.get(ShopUi.route.key)?.startsWith("new|") == true }
        ticks(6)
        org.junit.Assert.assertNull(ShopConnect.page)
        org.junit.Assert.assertTrue((Selection.current as Selected.GameItem).game.remote != null)
        snap("shop-guide-11-shop-$tag")
    }

    /**
     * The other screen through "You're connected!", picture by picture: the count goes up in place, and the words never
     * go and come back.
     */
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun connectedStaysStill() {
        Store.init(ctx)
        val name = "after"
        fun say(count: String) { Selection.current = Selected.Setting(Tx.s(R.string.shop_guide_done_title), "", count, Palette.Mint, Tx.s(R.string.shop_guide_to_shop)) }
        fun files(n: Int) = Tx.p(R.plurals.shop_found, n)
        bottom("shop-flash-$name-0") { say(Tx.s(R.string.shop_looking)) }
        val view = rule.activity.window.decorView
        // Where the title stands at first: the count's own row lies right under it.
        val title = rule.onNode(androidx.compose.ui.test.hasText(Tx.s(R.string.shop_guide_done_title)), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        fun ink(): Int {
            snap("shop-flash-frame")
            val b = android.graphics.BitmapFactory.decodeFile(File(dir, "shop-flash-frame.png").path)
            // How much of the title is there: its bright pixels.
            var n = 0
            for (y in title.top.toInt() until title.bottom.toInt() step 2) for (x in 0 until view.width step 2) { val c = b.getPixel(x, y); if (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) > 600) n++ }
            return n
        }
        val still = ink()
        val inks = ArrayList<Int>()
        for ((i, n) in listOf(96, 1_840, 9_300, 41_000).withIndex()) {
            say(files(n))
            for (f in 1..5) { rule.mainClock.advanceTimeBy(48); rule.waitForIdle(); inks += ink(); if (i == 1) File(dir, "shop-flash-frame.png").copyTo(File(dir, "shop-flash-$name-$f.png"), true) }
        }
        println("FLASH $name still=$still frames=$inks")
        org.junit.Assert.assertTrue("$still $inks", still > 0 && inks.all { it >= still * 9 / 10 })
    }

    // --- The PC has moved, and covers -----------------------------------------------------------------------------------

    /** A home where [pcs] are at their addresses, for the search and for the connection alike. */
    private fun homeOf(pcs: Map<String, FakePc>): () -> java.net.Socket = {
        object : java.net.Socket() {
            override fun connect(endpoint: java.net.SocketAddress, timeout: Int) {
                val to = pcs[(endpoint as java.net.InetSocketAddress).address.hostAddress] ?: throw java.io.IOException("nobody")
                super.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), to.port), timeout)
            }
        }
    }

    /** The router gave the PC a new address: the Shop finds it, asks once, and nothing but the PC picked hears the password. */
    private fun moved(tag: String) {
        Store.init(ctx); PcGames.init(ctx); Libraries.all = emptyList()
        val files = specs.associate { "${it.sys}/${it.title}.${mapOf("snes" to "sfc", "gba" to "gba", "gb" to "gb", "nes" to "nes").getValue(it.sys)}" to ByteArray(64) }
        val auth = io.github.zahakj.tandem.remote.Wire.basic("tandem", "secret")
        pc = FakePc(answer = FakePc.folder(files, auth))
        // At the old address, a machine that asks for a password of its own.
        val other = FakePc { FakePc.Say(401, headers = mapOf("WWW-Authenticate" to "Basic realm=\"printer\"")) }
        val at = java.util.concurrent.ConcurrentHashMap(mapOf("192.168.1.20" to pc))
        try {
            PcGames.socket = homeOf(at); PcGames.wifi = { io.github.zahakj.tandem.remote.HomeWifi(java.net.InetAddress.getByName("192.168.1.30"), 24, homeOf(at)) }
            PcGames.connect(PcConfig(PcConfig.FOLDER, "192.168.1.20:8080", "tandem", "secret", lookUp = false))
            until { !PcGames.looking && PcGames.syncedAt > 0 }
            org.junit.Assert.assertEquals("learnt on the way", "share", io.github.zahakj.tandem.remote.PcStore.config.greeting)
            Libraries.all = PcGames.blend(emptyList(), Platforms.all(ctx), false, listOf(Library.romsDir))
            at["192.168.1.20"] = other; at["192.168.1.42"] = pc
            val before = pc.asked.size
            page("shop-moved-$tag", tag = tag, act = {
                PcGames.look(force = true)
                soon { Confirm.request != null }
            })
            org.junit.Assert.assertEquals(listOf("192.168.1.42"), PcGames.elsewhere)
            org.junit.Assert.assertTrue("the machine at the old address hears nothing", other.asked.isNotEmpty() && other.asked.all { it.method == "OPTIONS" && "authorization" !in it.headers })
            org.junit.Assert.assertTrue("nor does the new one before the press", pc.asked.drop(before).all { "authorization" !in it.headers })
            rule.runOnUiThread { Confirm.request!!.action(); Confirm.request = null }
            soon { !PcGames.looking && PcGames.reach == Reach.Here }
            org.junit.Assert.assertEquals("192.168.1.42:8080", io.github.zahakj.tandem.remote.PcStore.config.address)
            org.junit.Assert.assertEquals(specs.size, PcGames.games.values.sumOf { it.size })
            org.junit.Assert.assertEquals(emptyList<String>(), PcGames.elsewhere)
        } finally { PcGames.socket = { java.net.Socket() }; PcGames.wifi = io.github.zahakj.tandem.remote.HomeWifi::of; ShopUi.askedMoved = null; other.close() }
    }
    @Test fun shopMoved() = moved("en")
    @Test fun shopMovedArabic() = moved("ar")

    /** [art] with one see-through corner, so that it stays a PNG: this computer's own JPEG reader can't be used by two threads. */
    private fun clear(art: File): ByteArray {
        val b = android.graphics.BitmapFactory.decodeFile(art.path).copy(Bitmap.Config.ARGB_8888, true).apply { setHasAlpha(true); setPixel(0, 0, 0) }
        return java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** Pictures kept beside the games come by themselves; the rest wait for a yes to the player's sources, asked once. */
    private fun covers(tag: String) {
        Store.init(ctx); PcGames.init(ctx); Libraries.all = emptyList()
        Library.romsDir.mkdirs()
        val names = specs.map { s -> s to "${s.sys}/${s.title}.${mapOf("snes" to "sfc", "gba" to "gba", "gb" to "gb", "nes" to "nes").getValue(s.sys)}" }
        val files = HashMap(names.associate { it.second to ByteArray(it.first.kb * 1024) })
        for ((s, path) in names) if (s.sys != "snes") {
            val art = ShotArt.draw(File(dir, "art/shop/${s.title.replace(' ', '-')}-box.png"), 500, 700, ShotArt.Kind.Box, ShotArt.Tint(s.sky.toInt(), s.glow.toInt()), s.title.uppercase(), s.kb)
            files[if (s.sys == "nes") path.substringBeforeLast('.') + ".png" else "downloaded_media/${s.sys}/covers/${s.title}.png"] = clear(File(art))
        }
        pc = FakePc(answer = FakePc.folder(files))
        PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${pc.port}", "tandem", "x"))
        fun blend() { Libraries.all = PcGames.blend(emptyList(), Platforms.all(ctx), false, listOf(Library.romsDir)) }
        until { !PcGames.looking && PcGames.syncedAt > 0 }; blend()
        until { PcGames.games.values.sumOf { it.size } == specs.size }
        // What the other pictures of this class gave these games.
        Store.updateAll(names.associate { (s, path) -> "${s.sys}/${path.substringAfterLast('/')}" to { m: GameMeta -> m.copy(box = null, hero = null) } })
        page("shop-covers-ask-$tag", tag = tag, act = { soon { Confirm.request != null } })
        fun kept() = io.github.zahakj.tandem.remote.PcStore.config.let { it.lookUp to it.lookUpLater }
        org.junit.Assert.assertEquals("asking keeps nothing", null to null, kept())
        // Gone without an answer (Home does this): the Shop asks again.
        rule.runOnUiThread { Confirm.request = null; Nav.focusTick++ }
        org.junit.Assert.assertEquals(null to null, kept())
        soon { Confirm.request != null }
        val today = java.time.LocalDate.now().toEpochDay()
        rule.runOnUiThread { Confirm.back() }
        org.junit.Assert.assertEquals("B is not now", null to today, kept())
        ticks(6); Thread.sleep(1_500); ticks(6)
        org.junit.Assert.assertNull("not twice in a day", Confirm.request)
        // Another day it asks once more, and B is the end of it.
        rule.runOnUiThread { PcGames.update { it.copy(lookUpLater = today - 1) } }
        soon { Confirm.request != null }
        rule.runOnUiThread { Confirm.back() }
        org.junit.Assert.assertEquals(false, kept().first)
        ticks(6); Thread.sleep(500); ticks(6)
        snap("shop-covers-$tag")
        for (t in listOf("Brick Harbor", "Moon Miner", "Cloud Post")) org.junit.Assert.assertTrue("$t has its picture", io.github.zahakj.tandem.Libraries.of(remote(t))!!.box(remote(t))!!.isFile)
        val pictures = pc.asked.filter { it.method == "GET" }.map { it.path }
        org.junit.Assert.assertEquals("each asked for once", pictures.toSet().size, pictures.size)
        // Fetched, the picture goes along: nothing is asked for it again, and it stays with the game.
        val g = remote("Tiny Tides")
        val file = File(Library.romsDir, "gb/Tiny Tides.gb")
        rule.runOnUiThread { io.github.zahakj.tandem.remote.PcCovers.want(g) }
        until { io.github.zahakj.tandem.remote.PcCovers.of(g.remote!!) != null }
        PcGames.get(PcGames.offer(g))
        until { ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); file.isFile && PcGames.jobs.single().stage == Stage.Done }
        until { File(Library.romsDir, "downloaded_media/gb/icon").list().orEmpty().any { it.startsWith("Tiny Tides.") } }
        org.junit.Assert.assertEquals(1, pc.asked.count { "Tiny%20Tides.png" in it.path })
    }
    @Test fun shopCovers() = covers("en")
    @Test fun shopCoversArabic() = covers("ar")

    /** B is the step before on every page, and the search never outlives its own. */
    @Test fun guideBack() {
        val tried = java.util.concurrent.CopyOnWriteArrayList<String>()
        guide("shop-guide-back-en") {
            ShopConnect.wifi = { home(null, tried) }
            to(Page.Find); ticks(3)
            org.junit.Assert.assertTrue(tried.isNotEmpty())
            val seen = mutableListOf<Page?>()
            repeat(5) { ShopConnect.back(); seen += ShopConnect.page }
            org.junit.Assert.assertEquals(listOf(Page.Command, Page.Folders, Page.Program, Page.Kind, null), seen)
            Thread.sleep(600); val n = tried.size; Thread.sleep(900)
            org.junit.Assert.assertEquals("still looking", n, tried.size)
            ShopConnect.open(); to(Page.Other); ShopConnect.back()
            org.junit.Assert.assertEquals(Page.Romm, ShopConnect.page)
            ShopConnect.back(); ShopConnect.back()
            org.junit.Assert.assertNull(ShopConnect.page)
        }
    }

    /** Private mode: the page says so, and no address is asked. */
    @Test fun guidePrivate() {
        val tried = java.util.concurrent.CopyOnWriteArrayList<String>()
        Store.init(ctx); io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(privateMode = true) }
        try { both("shop-guide-5d-private") { ShopConnect.wifi = { home(null, tried) }; to(Page.Find) } } finally { io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(privateMode = false) } }
        org.junit.Assert.assertEquals(0, tried.size)
        org.junit.Assert.assertEquals(ShopConnect.Looking.Private, ShopConnect.looking)
    }

    /** What stopped or waits says why, and A is what helps. */
    private fun stopped(name: String, tag: String) {
        connect()
        val q = PcGames::class.java.getDeclaredMethod("setJobs", List::class.java).apply { isAccessible = true }
        fun job(t: String, stage: Stage, trouble: io.github.zahakj.tandem.remote.Trouble? = null) = remote(t).let { g -> io.github.zahakj.tandem.remote.Job(g.remote!!.path, g.key, g.title, g.platform.id, Library.romsDir.path, Library.romsDir.path + "/" + g.platform.id, listOf(io.github.zahakj.tandem.remote.Part(g.remote!!.path, g.remote!!.size, to = g.file.name)), stage = stage, trouble = trouble) }
        page(name, ShopUi.DOWNLOADS, tag) {
            q.invoke(PcGames, listOf(
                job("Coral Quest", Stage.Failed, io.github.zahakj.tandem.remote.Trouble.NoRoom), job("Owl Night", Stage.Failed, io.github.zahakj.tandem.remote.Trouble.Denied),
                job("Paper Sky", Stage.Failed, io.github.zahakj.tandem.remote.Trouble.Exists), job("Marble Garden", Stage.Waiting), job("Tiny Tides", Stage.Waiting),
            )); Nav.focusTick++
        }
        val s = Selection.current as Selected.Setting
        org.junit.Assert.assertEquals(Tx.s(R.string.shop_fix_room) to Tx.s(R.string.shop_trouble_room), s.action to s.detail)
        rule.runOnUiThread { q.invoke(PcGames, emptyList<Any>()) }
    }
    @Test fun downloadsStopped() = stopped("shop-downloads-stopped-en", "en")
    @Test fun downloadsStoppedArabic() = stopped("shop-downloads-stopped-ar", "ar")

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun guideBottom() { Store.init(ctx); bottom("shop-guide-bottom-en") { Selection.current = Selected.Setting(Tx.s(R.string.shop_guide_command_title), Tx.s(R.string.shop_guide_step, 3, 4), Tx.s(R.string.shop_guide_command), Palette.Mint, Tx.s(R.string.shop_guide_next)) } }

    private fun settings(name: String, tag: String = "en") { connect(); Nav.route = Route.SettingsPage(ShopUi.SETTINGS); shoot(name, tag) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsPage(ShopUi.SETTINGS) } } }
    @Test fun settings() = settings("shop-settings-en")
    @Test fun settingsFrench() = settings("shop-settings-fr", "fr")

    private fun home(layout: String) { connect(pace = 200); PcGames.get(PcGames.offer(remote("Coral Quest"))); until { PcGames.jobs.any { PcGames.gotOf(it) > 900_000 } }; Nav.route = Route.Home; shoot("shop-home-$layout-en", look = { it.copy(homeLayout = layout) }) { Box(Modifier.fillMaxSize().padding(top = if (layout == "grid") androidx.compose.ui.unit.Dp(0f) else TopBarHeight)) { HomeScreen(Libraries.all.orEmpty()) }; if (layout != "grid") TopBar() } }
    @Test fun homeGrid() = home("grid")
    @Test fun homeShelves() = home("shelves")
    @Test fun homeCarousel() = home("carousel")
    @Test fun homeList() = home("list")
    @Test fun homeConsole() = home("console")
    @Test fun homePrism() = home("prism")
    @Test fun homeOrbit() = home("orbit")
    @Test fun homeSpotlight() = home("spotlight")
    @Test fun homeStage() = home("stage")
    @Test fun homeLibrary() = home("library")
    @Test fun systemPage() { connect(); Nav.route = Route.System("snes"); shoot("shop-system-page-en") { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen(Route.System("snes")) } } }

    private fun bottom(name: String, tag: String = "en", select: () -> Unit) { select(); shoot(name, tag) { androidx.compose.runtime.CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) { BottomContent() } } }
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun bottomGame() { connect(); bottom("shop-bottom-en") { Selection.current = Selected.GameItem(remote("Coral Quest")) } }
    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun bottomGameArabic() { connect(); bottom("shop-bottom-ar", "ar") { Selection.current = Selected.GameItem(remote("Coral Quest")) } }
}

private object NoFadeShop : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().transitionFactory(coil.transition.Transition.Factory.NONE).allowHardware(false).build())
}
