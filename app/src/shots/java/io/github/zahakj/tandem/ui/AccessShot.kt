package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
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

/**
 * Settings › Playing › Device access (AccessSettings.kt): the row in each state, its choices, the question before the
 * handheld's own is turned on, and the welcome's step. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class AccessShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "access").apply { mkdirs() }

    /** A screen: its pixels and density. The Thor's top one, a Pocket Duo's, and a small 4:3 handheld with only one. */
    private enum class On(val w: Int, val h: Int, val dpi: Int) { Thor(1920, 1080, 369), Duo(1920, 1080, 400), One(1280, 960, 360) }

    @After fun reset() {
        Access.reset(); Handheld.reset(); Confirm.close()
        ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir.resolve("device-access").delete()
        ChoicePicker.close()
        ScreenRoles.hasBottom = true
        Store.updateSettings { it.copy(welcomeDone = true) }
    }

    private fun shoot(name: String, tag: String, on: On, way: Access.Way? = null, state: Handheld.State = Handheld.State.Off, offered: Boolean = true, page: String = this.page, row: String = "Playing/Device access", text: Float = 1f, open: () -> Unit = {}) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        Lang.choose(tag)
        ScreenRoles.hasBottom = on != On.One
        way?.let { ctx.noBackupFilesDir.resolve("device-access").writeText(it.id) }
        Access.reset()
        FocusMemory.remember(SettingsCategories.route(page).key, row)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(on.dpi / 160f, text)) {
                TandemTheme {
                    Box(Modifier.requiredSize((on.w * 160f / on.dpi).dp, (on.h * 160f / on.dpi).dp).background(Palette.Night)) {
                        if (Store.settings.welcomeDone) Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsPage(page) }
                        ChoicePickerOverlay()
                        ConfirmOverlay()
                    }
                }
            }
        }
        rule.runOnUiThread { PictureStage.show(rule.activity, "start", tag) }
        // The stage opens its page (the Start panel) a moment later: away with it.
        settle(1600)
        StartMenu.close(); Nav.goNow(Route.Home)
        rule.runOnUiThread { service(state, offered); Handheld.offered = offered; ShizukuWatch.version++ }
        settle(300)
        rule.runOnUiThread(open)
        settle(4000)
        // The service hangs, refuses, or starts a helper, off the main thread.
        val until = System.nanoTime() + 5_000_000_000
        while (way == Access.Way.Handheld && Handheld.state != state && System.nanoTime() < until) settle(100)
        settle(300)
        org.junit.Assert.assertEquals(state, Handheld.state)
        val full = SettingsClarityShot.picture(rule.activity)
        val bmp = Bitmap.createBitmap(full, (full.width - on.w) / 2, (full.height - on.h) / 2, on.w, on.h)
        File(dir, "$name-${on.name.lowercase()}-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A stand-in for the maker's service, after which device access is in [state]. */
    private fun service(state: Handheld.State, offered: Boolean) {
        val ctx = rule.activity.applicationContext
        ctx.applicationInfo.nativeLibraryDir = "/data/app/~~a==/${ctx.packageName}-b==/lib/arm64"
        val b = object : android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                if (state == Handheld.State.Silent) Thread.sleep(60_000)
                if (state != Handheld.State.On) return false
                val token = Regex("libaccess\\.so s \\d+ ([0-9a-f]+) ").find(data.createStringArray()!![0])!!.groupValues[1]
                Thread { Handheld.take(2000, token, object : android.os.Binder() { override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean { reply?.writeNoException(); return true } }) }.start()
                return true
            }
        }
        Handheld.built = { true }; Handheld.maker = io.github.zahakj.tandem.access.MakerService({ if (offered) b else null }, answerMs = 300)
        // Whatever was tried before the stand-in was there counts for nothing.
        if (state != Handheld.State.Off) Thread { Handheld.turnOn(ctx) }.start()
    }

    private fun settle(ms: Int) = repeat(ms / 100) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(5) }

    private val page = "play"
    private val cards: () -> Unit = { PictureStage.row(page, "Playing/Device access")!!.let(ChoicePicker::open) }
    private val question: () -> Unit = { askHandheld(rule.activity) }

    @Test fun thorEn() = shoot("page", "en", On.Thor)
    @Test fun duoAr() = shoot("page", "ar", On.Duo)
    @Test fun onEn() = shoot("on", "en", On.Thor, Access.Way.Handheld, Handheld.State.On)
    @Test fun silentEn() = shoot("silent", "en", On.Duo, Access.Way.Handheld, Handheld.State.Silent)
    @Test fun refusedFr() = shoot("refused", "fr", On.Duo, Access.Way.Handheld, Handheld.State.Refused)
    @Test fun withoutOne() = shoot("shizuku", "en", On.One, offered = false)
    @Test fun cardsEn() = shoot("cards", "en", On.Thor, open = cards)
    @Test fun cardsAr() = shoot("cards", "ar", On.Duo, open = cards)
    @Test fun askEn() = shoot("ask", "en", On.Thor, open = question)
    @Test fun askAr() = shoot("ask", "ar", On.Duo, open = question)
    @Test fun askFrOne() = shoot("ask", "fr", On.One, open = question)
    @Test fun askJa() = shoot("ask", "ja", On.Duo, open = question)
    @Test fun askEnOne() = shoot("ask", "en", On.One, open = question)
    @Test fun askArOne() = shoot("ask", "ar", On.One, open = question)
    @Test fun askEsOne() = shoot("ask", "es", On.One, open = question)
    @Test fun askJaOne() = shoot("ask", "ja", On.One, open = question)
    @Test fun askPtOne() = shoot("ask", "pt-BR", On.One, open = question)
    @Test fun askZhOne() = shoot("ask", "zh-CN", On.One, open = question)
    /** A chosen button needs access: the handheld's own first, Android's page beside it. */
    private val first = { OneYesAsk.go(ApplicationProvider.getApplicationContext(), io.github.zahakj.tandem.access.OneYes.Need.Keys, page = {}); Thread.sleep(400) }
    @Test fun firstEn() = shoot("first", "en", On.Thor, open = first)
    @Test fun firstAr() = shoot("first", "ar", On.Duo, open = first)
    @Test fun firstFrOne() = shoot("first", "fr", On.One, open = first)
    @Test fun firstEsOne() = shoot("first", "es", On.One, open = first)
    /** What is on for Tandem, said on the row. */
    private val given = { org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); io.github.zahakj.tandem.access.OneYes.bump() }
    /** Showing over games was taken away in Android's settings. */
    private val again = {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); io.github.zahakj.tandem.access.OneYes.has(ctx, io.github.zahakj.tandem.access.OneYes.Need.Overlay)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        OneYesAsk.go(ctx, io.github.zahakj.tandem.access.OneYes.Need.Overlay, page = {}); Thread.sleep(400)
    }
    @Test fun givenEn() = shoot("given", "en", On.Duo, Access.Way.Handheld, Handheld.State.On, open = given)
    /** The guide's picture of the row (site/assets/screenshots/guide/device-access.webp). */
    @Test fun givenGuide() = shoot("given", "en", On.Thor, Access.Way.Handheld, Handheld.State.On, open = given)
    @Test fun givenOffEn() = shoot("given-off", "en", On.Duo, Access.Way.Off, open = given)
    @Test fun againEn() = shoot("again", "en", On.Thor, Access.Way.Handheld, Handheld.State.On, open = again)
    @Test fun againArOne() = shoot("again", "ar", On.One, Access.Way.Handheld, Handheld.State.On, open = again)
    @Test fun givenArOne() = shoot("given", "ar", On.One, Access.Way.Handheld, Handheld.State.On, open = given)
    @Test fun askFr() = shoot("ask", "fr", On.Thor, open = question)
    private fun sleep(tag: String) = shoot("sleep", tag, On.One, Access.Way.Handheld, Handheld.State.On, page = "play/perf", row = "Performance & sleep/Pause games in sleep", text = 1.3f)
    @Test fun sleepEn() = sleep("en")
    @Test fun sleepAr() = sleep("ar")
    @Test fun sleepEs() = sleep("es")
    @Test fun sleepFr() = sleep("fr")
    @Test fun sleepJa() = sleep("ja")
    @Test fun sleepPt() = sleep("pt-BR")
    @Test fun sleepZh() = sleep("zh-CN")
}
