package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The cover rule's regression grid (data/CoverRule.kt, docs/ARCHITECTURE.md "Covers"): one shot per kind of art a
 * game may have, each a row per system (3DS, DS, GBA, Switch, Switch 2, Wii U, Windows, Vita) and a column per block
 * a view draws a cover in (a square grid tile, the carousel's portrait card, a wide card, a list row, the icon grid,
 * Spotlight's rail at the cover's shape, the Shelf's open Switch case). Every block
 * must be filled edge to edge with real art and nothing drawn round it; a box cropped in height keeps its top (the
 * pictures' white TOP strip); a tiny picture shows whole over its blur. Made-up art, each picture labelled with its
 * kind and size. Only with `-Ptandem.shots[=folder]`; compare against the last run before changing the rule.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w2600dp-h4400dp-mdpi")
class CoverGridShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val roms by lazy { File(dir, "art/cover-grid/roms") }

    /** A picture [w] x [h]: a gradient, a white TOP strip along its top, and its kind and size in the middle. */
    private fun picture(sys: String, folder: String, title: String, w: Int, h: Int, a: Int, b: Int, label: String) {
        val f = File(roms, "downloaded_media/$sys/$folder/$title.png")
        f.parentFile!!.mkdirs()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val soft = Paint().apply { color = android.graphics.Color.argb(80, 255, 255, 255); isAntiAlias = true }
        c.drawCircle(w * 0.5f, h * 0.55f, minOf(w, h) * 0.28f, soft)
        val strip = maxOf(4f, h * 0.09f)
        c.drawRect(0f, 0f, w.toFloat(), strip, Paint().apply { color = android.graphics.Color.WHITE })
        val t = Paint().apply { color = android.graphics.Color.BLACK; textSize = strip * 0.7f; isAntiAlias = true; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        c.drawText("TOP", w / 2f, strip * 0.78f, t)
        val l = Paint().apply { color = android.graphics.Color.WHITE; textSize = minOf(w, h) / 9f; isAntiAlias = true; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        c.drawText(label, w / 2f, h * 0.55f, l)
        c.drawText("${w}×$h", w / 2f, h * 0.55f + l.textSize * 1.2f, l)
        c.drawRect(1f, 1f, w - 1f, h - 1f, Paint().apply { color = android.graphics.Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = maxOf(2f, minOf(w, h) / 120f) })
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A system's row: its id, its label, its real box front's size (a scan at 4 px a mm), and its colours. */
    private class Sys(val id: String, val label: String, val front: Pair<Int, Int>, val a: Int, val b: Int, val two: Boolean = false)

    private val systems = listOf(
        Sys("n3ds", "3DS", 488 to 540, 0xFFD7182A.toInt(), 0xFF3A1020.toInt()),
        Sys("nds", "DS", 488 to 540, 0xFF5A6070.toInt(), 0xFF15161A.toInt()),
        Sys("gba", "GBA", 508 to 508, 0xFF2B2D72.toInt(), 0xFF101030.toInt()),
        Sys("switch", "Switch", 396 to 644, 0xFFE60012.toInt(), 0xFF401018.toInt()),
        Sys("switch", "Switch 2", 396 to 644, 0xFF202228.toInt(), 0xFFE60012.toInt(), two = true),
        Sys("wiiu", "Wii U", 518 to 732, 0xFF0F9AD6.toInt(), 0xFF0A2A44.toInt()),
        Sys("windows", "Windows", 600 to 900, 0xFF2E8B57.toInt(), 0xFF0E2A1A.toInt()),
        Sys("psvita", "Vita", 420 to 540, 0xFF1D57B8.toInt(), 0xFF0A1A40.toInt()),
    )

    /** One kind of art set, laid out for each system's game [title]. */
    private enum class Kit(val label: String) { Icon("only a square icon"), Box("a real box scan and a square icon"), Key("only key art"), Tiny("only a tiny picture"), Mixed("a 256 px icon as the box front, a 1024 px icon, a 3840 × 1240 hero") }

    private fun lay(kit: Kit, s: Sys, title: String) {
        val (fw, fh) = s.front
        when (kit) {
            Kit.Icon -> picture(s.id, "icon", title, 1024, 1024, s.a, s.b, "icon")
            Kit.Box -> {
                picture(s.id, "box2dfront", title, fw, fh, s.a, s.b, "box scan")
                picture(s.id, "icon", title, 1024, 1024, s.b, s.a, "icon")
            }
            Kit.Key -> {
                picture(s.id, "hero", title, 1920, 620, s.a, s.b, "hero")
                picture(s.id, "screenshot_title", title, 1280, 720, s.b, s.a, "title screen")
            }
            Kit.Tiny -> picture(s.id, "box2dfront", title, 140, 134, s.a, s.b, "tiny")
            Kit.Mixed -> {
                picture(s.id, "box2dfront", title, 256, 256, s.b, s.a, "256 front")
                picture(s.id, "icon", title, 1024, 1024, s.a, s.b, "icon")
                picture(s.id, "hero", title, 3840, 1240, s.a, s.b, "hero")
            }
        }
    }

    private fun library(kit: Kit): List<Game> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        roms.deleteRecursively(); roms.mkdirs()
        val platforms = Platforms.all(ctx)
        val games = systems.mapIndexed { i, s ->
            val title = "${s.label} game $i"
            lay(kit, s, title)
            val p = platforms.first { it.id == s.id }
            val ext = p.extensions.firstOrNull() ?: "bin"
            if (s.two) Game(p, File(roms, "${s.id}/$title.nup"), title, null, titleId = "0400AA00112${i}0000")
            else Game(p, File(roms, "${s.id}/$title.$ext"), title, null)
        }
        Libraries.all = games.groupBy { it.platform.id }.map { (id, gs) ->
            PlatformLibrary(gs.first().platform, gs, ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        return games
    }

    private val loading = java.util.concurrent.atomic.AtomicInteger()

    private fun loader() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).components { add(NoFadeGrid) }.eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) { loading.incrementAndGet() }
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) { loading.decrementAndGet() }
                override fun onCancel(request: coil.request.ImageRequest) { loading.decrementAndGet() }
                override fun onError(request: coil.request.ImageRequest, result: coil.request.ErrorResult) { loading.decrementAndGet() }
            }).build(),
        )
    }

    private fun settle(games: List<Game>) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        var quiet = 0
        var spent = 0L
        while (spent < 40_000) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(150)
            spent += 400
            var known = true
            rule.runOnUiThread { known = games.all { CoverArts.of(ctx, it) != null && ShelfPacks.of(ctx, it) != null } }
            quiet = if (known && loading.get() == 0) quiet + 1 else 0
            if (spent >= 3000 && quiet >= 3) break
        }
    }

    private fun shoot(kit: Kit) {
        val games = library(kit)
        loader()
        Lang.choose("en")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { Sheet(kit, games) } }
            }
        }
        settle(games)
        settle(games)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir, "cover-grid-${kit.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Sheet(kit: Kit, games: List<Game>) {
        val ctx = LocalContext.current
        val heads = listOf("square tile" to 100, "carousel card" to 150, "wide card" to 120, "list" to 40, "icon grid" to 90, "Spotlight" to 110, "Shelf front" to 98)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Covers with ${kit.label}", color = Palette.Text, fontSize = 22.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("", Modifier.width(90.dp))
                for ((h, w) in heads) Text(h, Modifier.width(w.dp), color = Palette.Muted, fontSize = 12.sp, maxLines = 2)
            }
            for ((i, g) in games.withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                Text(systems[i].label, Modifier.width(90.dp), color = Palette.Text, maxLines = 2)
                Box(Modifier.size(100.dp).clip(RoundedCornerShape(14.dp))) { GameArt(g) }
                Box(Modifier.size(150.dp, 214.dp).clip(RoundedCornerShape(12.dp))) { GameArt(g) }
                Box(Modifier.height(75.dp).aspectRatio(1.6f).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) { GameArt(g) }
                Box(Modifier.size(90.dp).clip(RoundedCornerShape(20.dp))) { TileArtView(TileArt.GameBox(g), 90.dp) }
                val (w, h) = SpotlightSteps.coverSize(CoverShapes.of(ctx, g), 110f, 150f)
                Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(8.dp))) { GameBoxArt(g, 150.dp) }
                Box(Modifier.size(98.dp, 160.dp).clip(RoundedCornerShape(4.dp))) { GameCover(g, 160.dp) }
            }
        }
    }

    @Test fun icon() = shoot(Kit.Icon)
    @Test fun box() = shoot(Kit.Box)
    @Test fun key() = shoot(Kit.Key)
    @Test fun tiny() = shoot(Kit.Tiny)
    @Test fun mixed() = shoot(Kit.Mixed)
}

/** Pictures without Coil's cross-fade, which Robolectric's held clock would freeze at its start (as in CoversShot). */
private object NoFadeGrid : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
