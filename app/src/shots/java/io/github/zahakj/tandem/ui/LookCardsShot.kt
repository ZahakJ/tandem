package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A look's card beside the home it gives: the card as it was drawn before (the theme's drawn style, whatever the look
 * wears), the card now, and the home's own system tiles with the look put on (the icon grid's tile art, and the
 * icon the other homes draw). Started from a home that had other icon art on. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class LookCardsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "looks").apply { mkdirs() }
    private var card by mutableStateOf<Look?>(null)

    /** The card as it was: the theme's backdrop and three systems drawn in the theme's icon style. */
    @Composable
    private fun Before(t: ThemeSpec, modifier: Modifier) {
        val systems = previewSystems()
        Box(modifier.background(t.backgroundDeep)) {
            Backdrop(t.backdrop, t.lavender, Modifier.fillMaxSize(), theme = t, moving = false)
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                systems.take(3).forEach { (id, short) ->
                    DrawnIcon(short, Devices.of(id), t.accents[(id.hashCode() and 0x7fffffff) % t.accents.size], 40.dp, style = t.iconStyle, theme = t)
                }
            }
        }
    }

    @Composable
    private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)

    @Composable
    private fun Sheet(gives: Look) {
        val spec = Themes.resolve(gives)
        val old = spec.copy(backdrop = BackdropStyle.of(gives.wallTop) ?: spec.backdrop)
        val systems = previewSystems(layout = "grid").take(3)
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Card before")
                Before(old, Modifier.size(184.dp, 104.dp).clip(RoundedCornerShape(12.dp)))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Card now")
                ThemeMiniature(gives, Modifier.size(184.dp, 104.dp).clip(RoundedCornerShape(12.dp)), spec = spec)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Home: icon grid tiles")
                Row(Modifier.size(184.dp, 104.dp).clip(RoundedCornerShape(12.dp)).background(Palette.NightDeep), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    systems.forEach { (id, short) ->
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(40.dp * Store.settings.look.gridRoundness))) { TileArtView(systemTileArt(id, short, SystemColors.of(id)), 40.dp) }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Home: other layouts")
                Row(Modifier.size(184.dp, 104.dp).clip(RoundedCornerShape(12.dp)).background(Palette.NightDeep), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    systems.forEach { (id, _) -> Libraries.byId(id)?.let { SystemIcon(it.platform, 40.dp) } }
                }
            }
        }
    }

    private val loading = java.util.concurrent.atomic.AtomicInteger()

    /** Pictures without the cross-fade (the held clock would leave it at its start), counted while they load. */
    private fun loader(ctx: android.content.Context) {
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).components { add(NoFadeLooks) }.eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
            }).build(),
        )
    }

    private fun shoot(name: String, look: Look) {
        // Set art is drawn off the main thread, then loaded: wait for the files of every system on the sheet, for the
        // loads to end, and for the screen to look again.
        val set = look.artSet?.takeIf { io.github.zahakj.tandem.data.ArtSets.isSet(it) }
        val ids = Libraries.all.orEmpty().map { it.platform.id }
        var quiet = 0
        var spent = 0
        while (spent < 60_000) {
            Thread.sleep(150)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(300); rule.waitForIdle()
            spent += 450
            var drawn = true
            if (set != null) rule.runOnUiThread { drawn = ids.all { SetArt.file(set, it, SetArt.Kind.Icon) != null } }
            quiet = if (drawn && loading.get() == 0) quiet + 1 else 0
            if (spent >= 1800 && quiet >= 3) break
        }
        org.junit.Assert.assertTrue("$name: set art not ready", quiet >= 3)
        val full = SettingsClarityShot.picture(rule.activity)
        val out = Bitmap.createBitmap(full, 0, 0, 1680, 300)
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun run(tag: String, dirty: (Look) -> Look) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        loader(ctx)
        Lang.choose("en")
        val pfs = Platforms.all(ctx)
        Libraries.all = listOf("switch", "gba", "psx").mapNotNull { id ->
            val p = pfs.firstOrNull { it.id == id } ?: return@mapNotNull null
            PlatformLibrary(p, listOf(Game(p, File(Library.romsDir, "$id/Game.rom"), "Game", null)), ArtIndex(emptyList(), true, emptyList()))
        }
        Store.updateSettings { it.copy(look = dirty(it.look.copy(homeLayout = "grid"))) }
        val start = Store.allSettings.look
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme { Themes.Driver(); Box(Modifier.fillMaxSize().background(Color(0xFF16161C))) { card?.let { Sheet(it) } } }
            }
        }
        for (s in (StarterLooks.all + StudioLooks.own)) {
            val gives = s.change(start)
            Store.updateSettings { it.copy(look = gives) }
            card = gives
            shoot("$tag-look-${s.id}", gives)
        }
        for (id in listOf("oled", "paper")) {
            val gives = themeWorn(start, id)
            Store.updateSettings { it.copy(look = gives) }
            card = gives
            shoot("$tag-theme-$id", gives)
        }
    }

    @Test fun fromAPlainHome() = run("plain") { it }

    @Test fun fromAHomeInNeonSetArt() = run("neon-set") { it.copy(artSet = ArtSet.Neon.id) }

    @Test fun fromAHomeWithADrawnStyle() = run("rune-drawn") { it.copy(iconPack = ThemePacks.ICONS_DRAWN, iconStyle = IconStyle.Rune.id) }
}

private object NoFadeLooks : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
