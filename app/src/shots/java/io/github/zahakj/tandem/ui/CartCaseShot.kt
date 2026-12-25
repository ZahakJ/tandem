package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The Case view on made-up games, at the size it has on the Thor's top screen: one folder each for the systems with
 * shapes of their own, a mixed folder, and a tall sheet with a game for every system. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class CartCaseShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val names = listOf("Comet Courier", "Lantern Bay", "Puddle Patrol", "Star Kite", "Owl Night", "Glass Garden", "Rocket Rally", "Tiny Tactics", "Sky Relay", "Drift Island", "Pocket Orchard", "Echo Shrine", "Night Bloom", "Coral Quest")
    private val hues = intArrayOf(0xFFEF8D5B.toInt(), 0xFF2E9BD6.toInt(), 0xFF5BC87F.toInt(), 0xFFEFC85B.toInt(), 0xFF9B7BEF.toInt(), 0xFFEF5B7B.toInt(), 0xFF38B8B0.toInt())

    /** The shape of the front of each system's box. */
    private fun front(id: String) = when (id) {
        "snes", "n64" -> 900 to 640
        "gb", "gbc", "gba", "psx", "dreamcast", "pcengine" -> 700 to 700
        "nds", "n3ds" -> 680 to 760
        "switch", "switch2", "psp" -> 460 to 760
        else -> 560 to 780
    }

    /** A cover: the title at its top, a face in its middle, hills under it. */
    private fun cover(name: String, title: String, w: Int, h: Int, hue: Int): String {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), hue, 0xFF1B1840.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.5f, h * 0.55f, w * 0.5f, 0xCCFFF0C8.toInt(), 0x00FFF0C8, Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.5f, h * 0.55f, w * 0.5f, p)
        p.shader = null
        val r = minOf(w, h) * 0.17f
        p.color = 0xFF2A2140.toInt(); c.drawCircle(w * 0.5f, h * 0.55f, r * 1.15f, p)
        p.color = 0xFFF6D3AE.toInt(); c.drawCircle(w * 0.5f, h * 0.58f, r, p)
        p.color = 0xFF2A2140.toInt(); c.drawCircle(w * 0.5f - r * 0.4f, h * 0.57f, r * 0.13f, p); c.drawCircle(w * 0.5f + r * 0.4f, h * 0.57f, r * 0.13f, p)
        p.color = 0xE6241C46.toInt()
        c.drawPath(android.graphics.Path().apply { moveTo(0f, h.toFloat()); lineTo(0f, h * 0.85f); quadTo(w * 0.3f, h * 0.68f, w * 0.55f, h * 0.84f); quadTo(w * 0.8f, h * 0.92f, w.toFloat(), h * 0.78f); lineTo(w.toFloat(), h.toFloat()); close() }, p)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; isFakeBoldText = true; textAlign = Paint.Align.CENTER; setShadowLayer(8f, 0f, 4f, 0xFF000000.toInt()) }
        t.textSize = 100f
        t.textSize = minOf(h * 0.16f, 100f * w * 0.86f / t.measureText(title))
        c.drawText(title, w / 2f, h * 0.2f, t)
        return File(dir, "art/cases").apply { mkdirs() }.let { File(it, "$name.png") }.also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
    }

    /** One game for each of [asked]: a system's id, and after a colon the region its file name says. */
    private fun games(asked: List<String>, titled: Boolean): List<Game> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        val updates = HashMap<String, (GameMeta) -> GameMeta>()
        val made = asked.mapIndexedNotNull { i, ask ->
            val id = ask.substringBefore(':')
            val region = ask.substringAfter(':', "USA")
            val p = Platforms.all(ctx).firstOrNull { it.id == id } ?: return@mapIndexedNotNull null.also { println("no system $id") }
            val title = if (titled) ask.replace(':', ' ') else names[i % names.size]
            val (w, h) = front(id)
            val g = Game(p, File("/sdcard/ROMs/$id/$title $i ($region).bin"), title, null)
            val box = cover("$id-$i-$titled", title, w, h, hues[i % hues.size])
            updates[g.key] = { m: GameMeta -> m.copy(box = box, status = if (!titled && i == 2) "playing" else m.status) }
            g
        }
        Store.updateAll(updates)
        val roms = File(dir, "art/cases/roms").apply { mkdirs() }
        Libraries.all = made.groupBy { it.platform }.map { (p, g) -> PlatformLibrary(p, g, ArtIndex(listOf(p.id), false, listOf(roms), roms)) }
        return made
    }

    private fun shoot(name: String, asked: List<String>, pick: Int?, theme: String? = null, titled: Boolean = false) {
        val made = games(asked, titled)
        if (theme != null) Store.updateSettings { it.copy(look = it.look.copy(theme = theme)) }
        Themes.init(ApplicationProvider.getApplicationContext())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(ctx).components { add(StillCovers) }.build())
        val items = made.map { g -> GridItem(g.key, TileKind.Game, g.title, g.platform.name, g.platform.name, SystemColors.of(g.platform.id), TileArt.GameBox(g), listOf(g), Selected.GameItem(g), default = false, open = {}, game = g) }
        val sections = listOf(ShelfSection("own", "Games", Palette.Mint, items, ""))
        val target = pick?.let { items[it].key }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f)).padding(top = 44.dp, bottom = 10.dp)) { CartCaseView("case-shot", sections, target, {}, {}, {}) }
                }
            }
        }
        repeat(20) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(150) }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        Canvas(bmp).drawBitmap(SettingsClarityShot.picture(rule.activity), 0f, 0f, null)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun folder(id: String, pick: Int? = 3, theme: String? = null, tag: String = "") = shoot("case-$id$tag", List(12) { id }, pick, theme)

    @Test fun n3ds() = folder("n3ds")
    @Test fun n3dsRest() = folder("n3ds", null, tag = "-rest")
    @Test fun n3dsLight() = folder("n3ds", theme = LIGHT, tag = "-light")
    @Test fun nds() = folder("nds")
    @Test fun gba() = folder("gba")
    @Test fun switch() = folder("switch")
    @Test fun switch2() = folder("switch2")
    @Test fun famicom() = shoot("case-nes-japan", List(12) { "nes:Japan" }, 3)
    @Test fun vita() = folder("psvita")
    @Test fun psp() = folder("psp")
    @Test fun mixed() = shoot("case-mixed", MIXED, 3)
    @Test fun mixedRest() = shoot("case-mixed-rest", MIXED, null)
    @Test fun mixedLight() = shoot("case-mixed-light", MIXED, 3, LIGHT)

    @Test @Config(sdk = [34], qualifiers = "w1920dp-h2120dp-port-mdpi")
    fun sheetCards() = shoot("sheet-1", listOf(
        "n3ds", "nds", "switch", "switch2", "psvita", "gb", "gbc", "gba", "n64", "snes", "snes:Japan", "nes", "nes:Japan", "fds",
        "virtualboy", "genesis", "genesis:Japan", "sega32x", "mastersystem", "sg1000", "gamegear", "pcengine", "neogeo", "ngpc", "wonderswan", "atarilynx", "atarijaguar", "atari2600",
    ), null, titled = true)

    @Test @Config(sdk = [34], qualifiers = "w1920dp-h2120dp-port-mdpi")
    fun sheetDiscs() = shoot("sheet-2", listOf(
        "atari5200", "atari7800", "colecovision", "intellivision", "channelf", "supervision", "vectrex", "psp", "psx", "ps2", "ps3", "ps4", "ps5", "gc",
        "wii", "wiiu", "xbox", "xbox360", "xboxone", "dreamcast", "saturn", "segacd", "pcenginecd", "neogeocd", "3do", "amiga", "c64", "windows", "android", "arcade", "ports", "pico8",
    ), null, titled = true)

    private companion object {
        const val LIGHT = "paper"
        val MIXED = listOf("n3ds", "gba", "psvita", "n64", "switch", "psp", "snes", "nds", "gb", "psx", "genesis", "gbc", "windows", "nes")
    }
}

/** Every cover without its fade: Robolectric holds its clock still. */
private object StillCovers : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}
