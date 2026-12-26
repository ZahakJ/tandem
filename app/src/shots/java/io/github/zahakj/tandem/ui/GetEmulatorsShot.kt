package io.github.zahakj.tandem.ui

import org.junit.Assert.assertTrue
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.R
import androidx.compose.ui.test.onAllNodesWithText
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.EmulatorFiles
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GetHold
import io.github.zahakj.tandem.GetItem
import io.github.zahakj.tandem.GetJob
import io.github.zahakj.tandem.GetStage
import io.github.zahakj.tandem.GetTrouble
import io.github.zahakj.tandem.GetVia
import io.github.zahakj.tandem.Handheld
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** "Get your emulators" in the first setup, on two screens and one, as big as the handheld shows it. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class GetEmulatorsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "getemu").apply { mkdirs() } }

    private class Screen(val w: Int, val h: Int, val density: Float, val font: Float = 1f, val one: Boolean = false)

    private val big = Screen(1920, 1080, 369f / 160f)
    private val small = Screen(1138, 854, 2f, one = true)
    private val strong = Handheld(34, 16, true, true)
    private val many = listOf("switch", "n3ds", "nds", "snes", "gba", "n64", "psx", "ps2", "psp", "wii", "gc", "wiiu", "ps3", "genesis", "arcade", "xbox")

    private fun settle(ms: Int) = repeat(ms / 100) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8)
    }

    private fun put(of: Any, name: String, value: Any?) {
        val f = of.javaClass.getDeclaredField("$name\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(null) as androidx.compose.runtime.MutableState<Any?>).value = value
    }

    private fun show(name: String, s: Screen, on: Handheld, systems: List<String>, installed: Set<String> = emptySet(), lang: String = "en", done: Boolean = false, words: Map<String, List<Int>> = emptyMap(), then: List<Pair<String, () -> Unit>> = emptyList()) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        val all = Platforms.all(ctx)
        val libs = systems.map { id -> all.first { it.id == id }.let { p -> PlatformLibrary(p, listOf(Game(p, File("/sdcard/ROMs/$id/Coral Quest.bin"), "Coral Quest", null)), ArtIndex(listOf(id), false, emptyList(), File("/sdcard/ROMs"))) } }
        Store.updateSettings { it.copy(welcomeDone = done, whatsNew = false, autoImportDone = true) }
        put(Emulators, "installed", installed + "com.android.vending")
        EmulatorGets.show()
        // On Wi-Fi, so that the list can be said yes to.
        net(wifi = true)
        EmulatorSetup.reset(); EmulatorSetup.like = on
        ScreenRoles.hasBottom = !s.one; ScreenRoles.plainSecond = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val here = android.content.res.Configuration(LocalConfiguration.current).apply { screenWidthDp = (s.w / s.density).toInt(); screenHeightDp = (s.h / s.density).toInt(); fontScale = s.font }
            CompositionLocalProvider(LocalConfiguration provides here, LocalDensity provides Density(s.density, s.font), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size((s.w / s.density).dp, (s.h / s.density).dp).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                }
            }
        }
        settle(1500)
        rule.runOnUiThread { Libraries.all = libs; while (Nav.back()) Unit; Nav.route = Route.Home; Welcome.step = 3 }
        // An earlier test's clock was ahead of this one's: Nav would take each screen opened now for a double press.
        Nav::class.java.getDeclaredField("lastGo").apply { isAccessible = true }.setLong(Nav, 0)
        settle(3500)
        // With the setup done there is only the home yet, which is no picture of this.
        if (!done) shoot(name, s) else assertTrue(runCatching { shoot("$name-home", s) }.exceptionOrNull() is AssertionError)
        for ((n, go) in then) { rule.runOnUiThread { go(); Nav.focusTick++ }; settle(1500); shoot("$name-$n", s, words[n] ?: STEP) }
    }

    /** The picture [name], once it is sure to show what it is of: one of these [words], in the language on the screen. */
    private fun shoot(name: String, s: Screen, words: List<Int> = STEP) {
        val here = words.map { Tx.s(it) }.any { w -> rule.onAllNodesWithText(w).fetchSemanticsNodes().any { it.boundsInRoot.let { b -> b.width > 0 && b.height > 0 } } } ||
            words === STEP && EmulatorSetup.asking != null && rule.onAllNodesWithText(Tx.s(R.string.getemu_skip_one)).fetchSemanticsNodes().isNotEmpty()
        assertTrue("$name.png doesn't show its page", here)
        val full = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { Bitmap.createBitmap(full, 0, 0, s.w, s.h).compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
    }

    /** The list to say yes to, as [on] would get it. */
    private fun items(on: Handheld): List<GetItem> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val picks = EmulatorPicks.load(ctx)
        val all = Platforms.all(ctx).filter { it.id in many }.sortedBy { many.indexOf(it.id) }.mapNotNull(::seen)
        return picks.plan(all, on).gets.filter { picks.fit(it.app, on) != io.github.zahakj.tandem.Fit.Heavy }.map { GetItem(it.app, it.systems, EmulatorGets.via(it.app), if (it.app.from.direct) EmulatorFiles.checked(it.app.from, on) else null) }
    }

    private fun net(wifi: Boolean) {
        val cm = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        org.robolectric.Shadows.shadowOf(cm).setActiveNetworkInfo(cm.getNetworkInfo(if (wifi) android.net.ConnectivityManager.TYPE_WIFI else android.net.ConnectivityManager.TYPE_MOBILE))
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    /** The list, on its way, and over, with everything that can stand in the way. */
    private fun getting(on: Handheld): List<Pair<String, () -> Unit>> {
        fun jobs(vararg s: Any) = items(on).filter { it.via == GetVia.Tandem }.mapIndexed { i, x ->
            val now = s.getOrElse(i) { GetStage.Waiting }
            GetJob(x.app.id, x.systems, x.file!!, now as? GetStage ?: GetStage.Failed, now as? GetTrouble)
        }
        fun others() = items(on).filter { it.via != GetVia.Tandem }
        return listOf(
            "list" to { EmulatorGets.show(offer = items(on)) },
            "coming" to { EmulatorGets.show(jobs = jobs(GetStage.Done, GetStage.Asking, GetStage.Ready, GetStage.Loading), others = others()) },
            "allow" to { EmulatorGets.show(jobs = jobs(GetStage.Ready, GetStage.Loading), others = others(), needsAllow = true) },
            "wifi" to { EmulatorGets.show(jobs = jobs(GetStage.Done), others = others(), held = GetHold.Wifi) },
            "trouble" to { EmulatorGets.show(jobs = jobs(GetTrouble.Key, GetTrouble.Damaged, GetTrouble.Room, GetTrouble.Declined, GetTrouble.Away, GetTrouble.Other, GetTrouble.Android).filter { it.stage == GetStage.Failed }) },
            "over" to { EmulatorGets.show(jobs = jobs(*Array(20) { GetStage.Done }), others = others(), landed = others().map { it.app.id }.toSet()) },
            "mobile" to { net(wifi = false); EmulatorGets.show(offer = items(on)) },
        )
    }

    @Test fun theGetting() = show("get-big", big, strong, many, then = getting(strong))
    @Test fun theGettingOne() = Handheld(34, 8, true, false).let { show("get-small", small, it, many, then = getting(it)) }
    @Test fun theGettingArabic() = Handheld(34, 8, true, false).let { show("get-small-ar", Screen(1138, 854, 2f, 1.3f, one = true), it, many, lang = "ar", then = getting(it)) }
    @Test fun theGettingJapanese() = Handheld(34, 8, true, false).let { show("get-small-ja", Screen(1138, 854, 2f, 1.3f, one = true), it, many, lang = "ja", then = getting(it)) }
    @Test fun theGettingFrench() = Handheld(34, 8, true, false).let { show("get-small-fr", Screen(1138, 854, 2f, 1.3f, one = true), it, many, lang = "fr", then = getting(it)) }
    /** The page of its own, and what a game without an emulator leads to. */
    @Test fun thePage() = show("page-big", big, strong, many, done = true, then = listOf(
        "all" to { EmulatorsUi.open() },
        "one" to { EmulatorsUi.open(ApplicationProvider.getApplicationContext(), Libraries.all!!.first { it.platform.id == "nds" }.platform) },
    ))

    /** A game that nothing plays, the page of its system, and what their buttons lead to. */
    private fun ways(name: String, s: Screen, on: Handheld, lang: String = "en") = show(name, s, on, listOf("nds", "snes"), lang = lang, done = true, words = mapOf("problem" to listOf(R.string.getemu_problem), "system" to listOf(R.string.library_system_emulators)), then = listOf(
        "problem" to { LaunchFx.problem = io.github.zahakj.tandem.LaunchProblem.NoEmulator(Libraries.all!!.first().games.first(), Libraries.all!!.first().platform.allPlayers.first()) },
        "problem-get" to { LaunchFx.problem = null; EmulatorsUi.open(ApplicationProvider.getApplicationContext(), Libraries.all!!.first().platform) },
        "system" to { EmulatorsUi.leave(); SystemsReturn.open = "nds"; Nav.goNow(Route.Systems) },
        "system-get" to { Nav.goNow(Route.Tool(EmulatorsUi.ID)); EmulatorGets.show(offer = items(on).filter { "nds" in it.systems }) },
    ))
    @Test fun theWays() = ways("ways-big", big, strong)
    @Test fun theWaysOne() = ways("ways-small", small, Handheld(34, 8, true, false))
    @Test fun theWaysArabic() = ways("ways-small-ar", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), lang = "ar")

    @Test fun theWaysJapanese() = ways("ways-small-ja", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), lang = "ja")
    @Test fun theWaysFrench() = ways("ways-small-fr", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), lang = "fr")

    private companion object {
        val STEP = listOf(
            R.string.getemu_title, R.string.getemu_title_pick, R.string.getemu_title_ready, R.string.getemu_list,
            R.string.getemu_coming, R.string.getemu_over, R.string.getemu_over_some,
        )
    }

    private fun ask(vararg ids: String): () -> Unit = { EmulatorSetup.asking = ids.toList() }

    @After fun over() { EmulatorGets.show(); EmulatorSetup.reset(); EmulatorSetup.like = null; put(Emulators, "installed", emptySet<String>()); ScreenRoles.hasBottom = true; SettingsClarityShot.twoScreens(); SettingsClarityShot.fresh() }

    @Test fun nothingYet() = show("big-many", big, strong, many, then = listOf("nds" to ask("nds"), "retroarch" to ask("snes", "gba", "n64", "genesis", "arcade")))
    @Test fun someReady() = show("big-some-ready", big, strong, many, setOf("com.retroarch.aarch64", "org.dolphinemu.dolphinemu", "org.ppsspp.ppsspp", "com.github.stenzek.duckstation"))
    @Test fun few() = show("big-few", big, strong, listOf("switch", "snes", "gba"))
    @Test fun weak() = show("big-weak", big, Handheld(33, 8, false, true), many)
    @Test fun noGames() = show("big-no-games", big, strong, emptyList(), then = listOf("picked" to { EmulatorSetup.systems = setOf("snes", "gba", "ps2") }))
    @Test fun ready() = show("big-all-ready", big, strong, listOf("snes", "gba"), setOf("com.retroarch.aarch64"))
    @Test fun one() = show("small-many", small, Handheld(34, 8, true, false), many, then = listOf("nds" to ask("nds")))
    @Test fun arabic() = show("big-many-ar", big, strong, many, lang = "ar", then = listOf("nds" to ask("nds")))
    @Test fun oneArabicLarge() = show("small-many-ar-large", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), many, lang = "ar")
    @Test fun japanese() = show("big-many-ja", big, strong, many, lang = "ja", then = listOf("nds" to ask("nds")))
    @Test fun french() = show("big-many-fr", big, strong, many, lang = "fr", then = listOf("nds" to ask("nds")))
    @Test fun oneJapaneseLarge() = show("small-many-ja-large", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), many, lang = "ja")
    @Test fun oneFrenchLarge() = show("small-many-fr-large", Screen(1138, 854, 2f, 1.3f, one = true), Handheld(34, 8, true, false), many, lang = "fr")
    @Test fun oneWeakReady() = show("small-weak-some-ready", small, Handheld(33, 4, false, false), many, setOf("com.retroarch.aarch64", "org.ppsspp.ppsspp"))
    @Test fun oneNoGames() = show("small-no-games", small, Handheld(34, 8, true, false), emptyList())
}
