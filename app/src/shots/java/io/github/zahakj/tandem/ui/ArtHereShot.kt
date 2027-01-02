package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Candidate
import io.github.zahakj.tandem.data.Gallery
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Scraper
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeSource
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The art chooser of a Switch game on a handheld where no source was signed in to: it says who was asked and who wasn't,
 * and everything that can be done about it is on the page. The sources are played by the test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ArtHereShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private lateinit var g: Game
    private val asked = ArrayList<String?>()
    /** Who was asked, each time. */
    private val who = ArrayList<Set<ScrapeSource>>()
    private var answer = Gallery(emptyMap(), emptyList())
    /** In the language of the page. */
    private var say: () -> Gallery = { answer }
    /** Holds the next answers back until it is completed. */
    private var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    private val keys = io.github.zahakj.tandem.data.ScrapeSettings(sgdbKey = "a", igdbClientId = "a", igdbSecret = "a", ssDevId = "a", ssDevPassword = "a")
    private val route get() = "art:${g.key}:Box"

    private fun start(tag: String = "en", one: Boolean = false, density: Float = 369f / 160f, font: Float = 1f, cfg: io.github.zahakj.tandem.data.ScrapeSettings = io.github.zahakj.tandem.data.ScrapeSettings(), closed: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(privateMode = closed) }
        ScreenRoles.hasBottom = !one
        Lang.choose(tag)
        ScrapeConfig.update { cfg }
        io.github.zahakj.tandem.data.SourceLimits.clear()
        val switch = Platforms.all(ctx).first { it.id == "switch" }
        g = Game(switch, File("/sdcard/ROMs/switch/Star Drift.nsp"), "Star Drift", null)
        Libraries.all = listOf(PlatformLibrary(switch, listOf(g), ArtIndex(emptyList(), true, emptyList())))
        Scraper.galleryForTests = { _, name, of -> asked += name; who += of; gate?.await() ?: kotlinx.coroutines.delay(1_000); say() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, font)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { GameEditorOverlays(); ArtSetupOverlay(); ConfirmOverlay(); TextEntryOverlay() } }
            }
        }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        ui { GameEditor.chooseArt(g) }; settle(4000)
    }

    @After fun over() {
        rule.runOnUiThread { Scraper.galleryForTests = null; FindArt.names.clear(); ArtSetup.closeSheet(); TextEntry.request = null; Confirm.request = null; GameEditor.closeChooser() }
        ScrapeConfig.update { io.github.zahakj.tandem.data.ScrapeSettings() }
        io.github.zahakj.tandem.data.SourceLimits.clear()
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(privateMode = false) }
        File(io.github.zahakj.tandem.Library.romsDir, "downloaded_media").deleteRecursively()
        ScreenRoles.hasBottom = true; Lang.choose("en")
    }

    private fun ui(f: () -> Unit) = rule.runOnUiThread(f)
    private fun settle(ms: Int = 3000) = repeat(ms / 250) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); io.github.zahakj.tandem.rest(60) }
    private fun save(name: String) { val b = SettingsClarityShot.picture(rule.activity); File(dir, "arthere-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
    private fun says(text: String) = rule.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun press(code: Int) {
        ui {
            val now = android.os.SystemClock.uptimeMillis()
            for (a in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
                rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, a, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
        settle(750)
    }
    /** Down the page with the D-pad to [item]. */
    private fun downTo(item: String) {
        repeat(14) { if (FocusMemory.holder(route) != item) press(android.view.KeyEvent.KEYCODE_DPAD_DOWN) }
        assertEquals(item, FocusMemory.holder(route))
    }

    /** Nothing found: every way on can be reached, an account goes in over the page, and the page asks again by itself. */
    @Test(timeout = 240_000) fun nothingFound() {
        start(); save("nothing")
        assertEquals("asked once", 1, asked.size)
        for (t in listOf(Tx.s(io.github.zahakj.tandem.R.string.library_art_another_name), Tx.s(io.github.zahakj.tandem.R.string.library_gedit_find), "LaunchBox")) assertTrue(t, says(t))
        downTo("name"); downTo("find"); downTo("source:LaunchBox"); save("nothing-down")
        downTo("source:SteamGridDb")
        press(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(ScrapeSource.SteamGridDb, ArtSetup.sheet); save("account")
        ui { Buttons.press(Button.R1) }; settle(1000)
        assertEquals("the page below stays on its kind", MediaKind.Box, GameEditor.artKind)
        answer = Gallery(mapOf(MediaKind.Box to List(3) { Candidate(MediaKind.Box, "SteamGridDB", "/none/$it.png", "/none/$it.png") }), emptyList())
        ui { ScrapeConfig.update { it.copy(sgdbKey = "k") }; ArtSetup.closeSheet() }; settle(4000)
        assertEquals("asked again", 2, asked.size)
        assertEquals("still there", "source:SteamGridDb", FocusMemory.holder(route)); save("account-after")
    }

    /** Another name is asked for right here. */
    @Test(timeout = 240_000) fun anotherName() {
        start(); downTo("name"); press(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
        val r = TextEntry.request
        assertTrue("the keyboard", r != null)
        ui { TextEntry.request = null; r!!.onDone("Star Drift Deep") }; settle(4000)
        assertEquals(listOf(null, "Star Drift Deep"), asked.toList())
        assertTrue(says("Star Drift Deep")); save("another-name")
    }

    /** A cover of the same game under another system is offered. */
    @Test(timeout = 240_000) fun alreadyHere() {
        val at = File(io.github.zahakj.tandem.Library.romsDir, "downloaded_media/windows/covers/Star Drift (USA).png").apply { parentFile!!.mkdirs() }
        ShotArt.draw(at, 600, 900, ShotArt.Kind.Box, ShotArt.Tint(0xFF1B2A6B.toInt(), 0xFFFFB45B.toInt()), "STAR DRIFT", 7)
        start(); save("here")
        press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(at.path, FocusMemory.holder(route))
    }

    /** For the guide: covers to choose from, and the ways on below them. */
    @Test(timeout = 240_000) fun guidePicture() {
        val at = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "guide-art").apply { mkdirs() }
        val tints = listOf(0xFF1B2A6B.toInt() to 0xFFFFB45B.toInt(), 0xFF5B1F5E.toInt() to 0xFFFF9EB0.toInt(), 0xFF0F4F57.toInt() to 0xFFBFF0C8.toInt())
        val made = tints.mapIndexed { i, (a, b) -> File(at, "$i.png").also { ShotArt.draw(it, 600, 900, ShotArt.Kind.Box, ShotArt.Tint(a, b), "STAR DRIFT", 7 + i) } }
        answer = Gallery(mapOf(MediaKind.Box to made.mapIndexed { i, f -> Candidate(MediaKind.Box, listOf("LaunchBox", "SteamGridDB", "SteamGridDB")[i], f.path, f.path) }), emptyList())
        start(cfg = keys); press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT); save("guide")
    }

    /** Offline: it says so, and never that nothing was found. */
    @Test(timeout = 240_000) fun offline() {
        answer = Gallery(emptyMap(), emptyList(), unasked = true, offline = true)
        start(); save("offline")
        assertTrue(says(Tx.s(io.github.zahakj.tandem.R.string.library_art_offline)))
        assertTrue(!says(Tx.s(io.github.zahakj.tandem.R.string.library_art_nothing)))
    }

    private fun t(id: Int) = Tx.s(id)
    private val ok = android.view.KeyEvent.KEYCODE_DPAD_CENTER
    private fun found(s: ScrapeSource) = Gallery(mapOf(MediaKind.Box to List(3) { Candidate(MediaKind.Box, s.label, "/none/${s.name}$it.png", "/none/${s.name}$it.png") }), emptyList())

    /** One that refused its key, one whose limit is used up, and one without an answer. */
    private fun trouble() = Gallery(
        emptyMap(), emptyList(),
        trouble = mapOf(
            ScrapeSource.SteamGridDb to t(io.github.zahakj.tandem.R.string.scrape_down_sgdb_key),
            ScrapeSource.ScreenScraper to t(io.github.zahakj.tandem.R.string.scrape_down_ss_quota),
            ScrapeSource.Igdb to t(io.github.zahakj.tandem.R.string.scrape_note_igdb_short),
        ),
        refused = setOf(ScrapeSource.SteamGridDb), limits = mapOf(ScrapeSource.ScreenScraper to System.currentTimeMillis() + 3_600_000),
    )

    /** A refused key: its card opens instead of the same key being asked again, and a new one makes the page ask. */
    @Test(timeout = 240_000) fun refusedKey() {
        say = ::trouble
        start(cfg = keys); downTo("source:SteamGridDb"); save("refused")
        assertTrue(says(t(io.github.zahakj.tandem.R.string.scrape_down_sgdb_key)))
        press(ok)
        assertEquals("its card", ScrapeSource.SteamGridDb, ArtSetup.sheet)
        assertEquals("not asked with the same key", 1, who.size)
        say = { found(ScrapeSource.SteamGridDb) }
        ui { ScrapeConfig.update { it.copy(sgdbKey = "b") } }; settle(3000)
        assertEquals("not under the open card", 1, who.size)
        ui { ArtSetup.closeSheet() }; settle(4000)
        assertEquals("asked again by itself", 2, who.size)
        assertTrue(ScrapeSource.SteamGridDb in who[1])
        assertTrue(!says(t(io.github.zahakj.tandem.R.string.scrape_down_sgdb_key))); save("refused-after")
    }

    /** A changed login asks again though the same sources are on; the same one doesn't. */
    @Test(timeout = 240_000) fun changedKey() {
        start(cfg = keys)
        ui { ScrapeConfig.update { it.copy(sgdbKey = "a") } }; settle(3000)
        assertEquals(1, who.size)
        ui { ScrapeConfig.update { it.copy(igdbSecret = "b") } }; settle(3000)
        assertEquals(2, who.size)
    }

    /** A twice on a source without an answer asks that one, once; and none while the page still looks. */
    @Test(timeout = 240_000) fun twiceOnFailed() {
        say = ::trouble
        start(cfg = keys); downTo("source:Igdb")
        gate = kotlinx.coroutines.CompletableDeferred()
        press(ok); press(ok)
        assertEquals("once", 2, who.size)
        assertEquals("that one alone", setOf(ScrapeSource.Igdb), who[1])
        assertTrue(says(t(io.github.zahakj.tandem.R.string.library_gedit_find_looking))); save("asked-again")
        say = { found(ScrapeSource.Igdb) }
        ui { gate!!.complete(Unit) }; settle(3000)
        assertEquals(2, who.size)
        assertEquals("still there", "source:Igdb", FocusMemory.holder(route))
        assertTrue("the others keep their word", says(t(io.github.zahakj.tandem.R.string.scrape_down_sgdb_key)))
        assertTrue(!says(t(io.github.zahakj.tandem.R.string.scrape_note_igdb_short))); save("asked-again-after")
    }

    /** A changed login that fails, and the connection gone, leave the pictures on the page and say so; under another name they go. */
    @Test(timeout = 240_000) fun picturesStay() {
        say = { found(ScrapeSource.Igdb) }
        start(cfg = keys)
        val three = Tx.p(io.github.zahakj.tandem.R.plurals.library_art_found, 3)
        assertTrue(says(three))
        say = ::trouble
        ui { ScrapeConfig.update { it.copy(igdbSecret = "b") } }; settle(3000)
        assertEquals(2, who.size)
        assertTrue("still counted under them", says(three)); downTo("source:Igdb"); save("stays")
        assertTrue("its row says why", says(t(io.github.zahakj.tandem.R.string.scrape_note_igdb_short)))
        say = { Gallery(emptyMap(), emptyList(), unasked = true, offline = true) }
        press(ok); settle(3000)
        assertEquals(3, who.size)
        assertTrue("offline too", says(three)); save("stays-offline")
        say = ::trouble
        ui { FindArt.rename(g, "Star Drift Deep") }; settle(3000)
        assertEquals(4, who.size)
        assertTrue("another name", !says(three)); save("other-name")
    }

    @Test(timeout = 240_000) fun notWhileLooking() {
        say = ::trouble
        start(cfg = keys); downTo("source:Igdb")
        gate = kotlinx.coroutines.CompletableDeferred()
        ui { FindArt.rename(g, "Star Drift Deep") }; settle(1000)
        assertEquals(2, who.size)
        press(ok); press(ok)
        ui { gate!!.complete(Unit) }; settle(3000)
        assertEquals("only the page's own", 2, who.size)
    }

    /** A used-up limit: the row says so, and it isn't asked again until it is over or the account is another. */
    @Test(timeout = 240_000) fun limitUsedUp() {
        say = ::trouble
        start(cfg = keys); downTo("source:ScreenScraper"); save("limit")
        val used = t(io.github.zahakj.tandem.R.string.scrape_down_ss_quota)
        assertTrue(says(used))
        press(ok)
        assertEquals("not asked", 1, who.size)
        ui { ArtSetup.closeSheet() }; settle(1000)
        say = { Gallery(emptyMap(), emptyList()) }
        ui { FindArt.rename(g, "Star Drift Deep") }; settle(3000)
        assertEquals(2, who.size)
        assertTrue("the others only", ScrapeSource.ScreenScraper !in who[1] && ScrapeSource.Igdb in who[1])
        assertTrue("still said", says(used))
        ui { ScrapeConfig.update { it.copy(ssUser = "b", ssPassword = "b") } }; settle(3000)
        assertTrue("another account", ScrapeSource.ScreenScraper in who[2])
        assertTrue(!says(used))
    }

    /** Once the limit is over, A asks that one. */
    @Test(timeout = 240_000) fun limitOver() {
        say = ::trouble
        start(cfg = keys); downTo("source:ScreenScraper")
        ui { io.github.zahakj.tandem.data.SourceLimits.clear() }
        press(ok); settle(2000)
        assertEquals(listOf(setOf(ScrapeSource.ScreenScraper)), who.drop(1))
    }

    /** Private mode: LaunchBox's row says why it stays out, and offers no download. */
    @Test(timeout = 240_000) fun privateMode() {
        say = { Gallery(emptyMap(), listOf(io.github.zahakj.tandem.data.OFFLINE_NOTE), unasked = true) }
        start(closed = true); downTo("source:LaunchBox"); save("private")
        assertTrue(!says(Tx.s(io.github.zahakj.tandem.R.string.library_art_src_download, io.github.zahakj.tandem.data.LaunchBoxDb.APPROX_MB)))
        assertTrue(says(t(io.github.zahakj.tandem.R.string.panels_quick_private)))
        press(ok)
        assertTrue("no download asked", Confirm.request == null)
        ui { ArtSetup.closeSheet(); ArtSetup.downloadLaunchBox(rule.activity) }; settle(500)
        assertTrue("nor from its card", Confirm.request == null)
    }

    /** ScreenScraper's own answers, from a server here: a used-up limit says until when, a refused login doesn't. */
    @Test(timeout = 60_000) fun limitOrRefusal() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        fun down(code: Int): io.github.zahakj.tandem.data.SourceDown = io.github.zahakj.tandem.remote.FakePc { io.github.zahakj.tandem.remote.FakePc.Say(code) }.use { pc ->
            val e = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { io.github.zahakj.tandem.data.ScreenScraper(keys.copy(ssUser = "a"), "http://127.0.0.1:${pc.port}").signIn() }.exceptionOrNull()
            }
            e as io.github.zahakj.tandem.data.SourceDown
        }
        for (code in listOf(430, 431)) assertTrue("$code", down(code).until > System.currentTimeMillis())
        down(403).let { assertTrue(it.until == 0L && !it.passing) }
    }

    /** Opened offline, it looks by itself once the connection is back, and once. */
    @Test(timeout = 240_000) fun backOnline() {
        answer = Gallery(emptyMap(), emptyList(), unasked = true, offline = true)
        start(cfg = keys)
        assertEquals(1, who.size)
        answer = found(ScrapeSource.SteamGridDb)
        val cm = rule.activity.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val shadow = org.robolectric.Shadows.shadowOf(cm)
        shadow.setNetworkCapabilities(cm.activeNetwork, caps)
        ui { repeat(2) { shadow.networkCallbacks.toList().forEach { it.onCapabilitiesChanged(cm.activeNetwork!!, caps) } } }; settle(4000)
        assertEquals(2, who.size)
        assertTrue(!says(t(io.github.zahakj.tandem.R.string.library_art_offline))); save("back-online")
    }

    @Test(timeout = 240_000) fun arabic() { start("ar"); downTo("find"); save("arabic") }
    @Test(timeout = 240_000) fun arabicTrouble() { say = ::trouble; start("ar", cfg = keys); downTo("source:SteamGridDb"); save("arabic-trouble") }
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test(timeout = 240_000) fun smallTrouble() { say = ::trouble; start(one = true, density = 2f, cfg = keys); downTo("source:SteamGridDb"); save("small-trouble") }
    @Test(timeout = 240_000) fun french() { start("fr", font = 1.3f); downTo("find"); save("french-large") }
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test(timeout = 240_000) fun small() { start(one = true, density = 2f); downTo("find"); save("small") }
}
