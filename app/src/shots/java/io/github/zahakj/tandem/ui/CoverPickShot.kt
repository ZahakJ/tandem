package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private object PlainPicks : coil.intercept.Interceptor {
    override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
        chain.proceed(chain.request.newBuilder().crossfade(false).build())
}

/**
 * Games with both a cover and a scan of their box front, with the strip such a box has down its side: which one shows
 * with square covers asked for, and when the player chose the cover by hand. Made-up games. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h700dp-xhdpi")
class CoverPickShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val roms by lazy { File(dir, "art/cover-pick/roms") }

    private class Made(val system: String, val title: String, val front: Pair<Int, Int>, val sky: Int, val glow: Int)
    private val made = listOf(
        Made("nds", "Moon Orchard", 1000 to 1000, 0xFF1C2C6B.toInt(), 0xFFFFB38A.toInt()),
        Made("gba", "Tiny Tactics", 1000 to 1000, 0xFF0F4A3C.toInt(), 0xFFB8F28A.toInt()),
        Made("n3ds", "Kite Harbour", 960 to 1000, 0xFF5B1E4F.toInt(), 0xFFFFD166.toInt()),
    )

    private fun draw(file: File, m: Made, w: Int, h: Int, strip: Boolean) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), m.sky, m.glow, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = 0xFFFFF6DE.toInt(); c.drawCircle(w * 0.68f, h * 0.34f, h * 0.15f, p)
        for ((i, up) in listOf(0.62f, 0.74f, 0.86f).withIndex()) {
            p.color = android.graphics.Color.argb(255, (m.sky shr 16 and 255) * (3 - i) / 4, (m.sky shr 8 and 255) * (3 - i) / 4, (m.sky and 255) * (3 - i) / 4)
            c.drawPath(Path().apply { moveTo(0f, h.toFloat()); lineTo(0f, h * up); cubicTo(w * 0.3f, h * (up - 0.14f + i * 0.05f), w * 0.6f, h * (up + 0.1f), w.toFloat(), h * (up - 0.05f)); lineTo(w.toFloat(), h.toFloat()); close() }, p)
        }
        val left = if (strip) w * 0.13f else 0f
        p.color = -1; p.isFakeBoldText = true; p.textAlign = Paint.Align.CENTER; p.textSize = w * 0.12f
        for ((i, word) in m.title.split(' ').withIndex()) c.drawText(word, left + (w - left) / 2, h * (0.14f + i * 0.11f), p)
        if (strip) {
            p.color = 0xFF17181C.toInt(); c.drawRect(0f, 0f, left, h.toFloat(), p)
            p.color = -1; p.textSize = left * 0.5f; c.save(); c.rotate(-90f, left / 2, h * 0.5f); c.drawText("BOX  FRONT  SCAN", left / 2, h * 0.5f + left * 0.18f, p); c.restore()
        }
        file.parentFile!!.mkdirs(); file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; bmp.recycle()
    }

    private fun shoot(name: String, shape: CoverShape, chosen: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx); roms.deleteRecursively()
        ScrapeConfig.update { it.copy(coverShape = shape) }
        val platforms = Platforms.all(ctx)
        val games = made.map { m ->
            val art = File(roms, "downloaded_media/${m.system}")
            val cover = File(art, "icon/${m.title}${if (chosen) "__tandem" else ""}.png")
            draw(cover, m, 512, 512, false)
            draw(File(art, "box2dfront/${m.title}.png"), m, if (chosen) 760 else m.front.first, m.front.second, true)
            val p = platforms.first { it.id == m.system }
            Game(p, File(roms, "${m.system}/${m.title}.${p.extensions.first()}"), m.title, null).also { g ->
                Store.update(g.key) { it.copy(box = cover.path, lockedFields = if (chosen) setOf(MediaKind.Box.field) else emptySet()) }
            }
        }
        Libraries.all = games.map { PlatformLibrary(it.platform, listOf(it), ArtIndex(listOf(it.platform.id), false, listOf(roms), roms)) }
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(ctx).components { add(PlainPicks) }.build())
        Lang.choose("en")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                Column(Modifier.fillMaxSize().background(Palette.Night).padding(28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    for ((label, w, h) in listOf(Triple("Square tile", 190, 190), Triple("Tall card", 190, 270))) Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.width(110.dp), color = Palette.Text, fontSize = 17.sp)
                        for (g in games) Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(16.dp))) { GameArt(g) }
                    }
                }
            }
        }
        repeat(24) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(150) }
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "cover-pick-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        ScrapeConfig.update { it.copy(coverShape = CoverShape.Box) }
    }

    @Test fun squareAskedFor() = shoot("square", CoverShape.Square, chosen = false)

    @Test fun chosenByHand() = shoot("by-hand", CoverShape.Box, chosen = true)
}
