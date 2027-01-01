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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The room of the music page with made-up albums: a dark cover, a pale one and none, by night and by day. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class MusicSketchShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "music").apply { mkdirs() }

    private class Fake(val file: String, val title: String, val artist: String, val album: String, val cover: Bitmap)

    private fun picture(paint: Canvas.(Paint) -> Unit): Bitmap =
        Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also { Canvas(it).paint(Paint(Paint.ANTI_ALIAS_FLAG)) }

    private val dark by lazy {
        picture { p ->
            p.shader = LinearGradient(0f, 0f, 512f, 512f, 0xFF05070F.toInt(), 0xFF141B38.toInt(), Shader.TileMode.CLAMP); drawRect(0f, 0f, 512f, 512f, p); p.shader = null
            p.color = 0xFF2B3F86.toInt(); drawCircle(350f, 190f, 120f, p)
            p.color = 0xFF8C2F4B.toInt(); drawRect(60f, 300f, 300f, 330f, p); drawRect(60f, 350f, 220f, 380f, p)
            p.color = 0xFF0A0D1A.toInt(); drawCircle(390f, 160f, 110f, p)
        }
    }
    private val pale by lazy {
        picture { p ->
            drawColor(0xFFF3EEE4.toInt())
            p.color = 0xFFE9B9A6.toInt(); drawCircle(200f, 230f, 110f, p)
            p.color = 0xFFBFD3C6.toInt(); drawCircle(310f, 280f, 110f, p)
            p.color = 0xFF6D665C.toInt(); drawRect(64f, 436f, 230f, 442f, p)
        }
    }
    private val fakes by lazy {
        listOf(
            Fake("dark", "Night Ferry", "Mira Holt", "Harbor Lights", dark),
            Fake("pale", "Paper Garden", "The Quiet Rooms", "Small Weather", pale),
            Fake("none", "Slow Train Home", "Oskar Lind", "Long Way Round", OwnCovers.draw("Long Way Round")),
        )
    }

    private var what by mutableStateOf<@Composable () -> Unit>({})
    private fun settle(ms: Int) = repeat(ms / 100) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }

    private fun shoot(name: String, w: Int = 1920, h: Int = 1080, density: Float = 369f / 160f, content: @Composable () -> Unit) {
        rule.runOnUiThread { what = { CompositionLocalProvider(LocalDensity provides Density(density)) { TandemTheme { Box(Modifier.requiredSize((w / density).dp, (h / density).dp).background(Palette.Night)) { content() } } } } }
        settle(400)
        val full = SettingsClarityShot.picture(rule.activity)
        val b = Bitmap.createBitmap(full, (full.width - w) / 2, (full.height - h) / 2, w, h)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle(); full.recycle()
    }

    @Composable
    private fun Words(f: Fake) = Column(Modifier.padding(start = 350.dp, top = 118.dp, end = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(f.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(f.artist, style = MaterialTheme.typography.titleLarge, color = Palette.Text.copy(alpha = .8f), maxLines = 1)
        Text(f.album, style = MaterialTheme.typography.titleMedium, color = Palette.Text.copy(alpha = .6f), maxLines = 1)
    }

    private val wide: (Size, Density) -> RoomPlan = { s, _ -> val c = s.height * .47f; RoomPlan(s, Rect(Offset(s.width * .11f, s.height * .13f), Size(c, c)), s.height * .70f) }

    @Test fun ideas() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent { Themes.Driver(); what() }
        for ((theme, day) in listOf(null to "night", "paper" to "day")) {
            if (theme != null) { Store.updateSettings { it.copy(look = it.look.copy(theme = theme)) }; settle(2500) }
            for ((i, f) in fakes.withIndex()) {
                val light = CoverLight.of(f.cover)
                val at = listOf(.62f, .35f, .85f)[i]
                shoot("a-${f.file}-$day") { WindowRoom(light, wide, { at }, Modifier.fillMaxSize()); Words(f) }
            }
            shoot("tile-$day", 900, 420, 3f) {
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    for ((icon, c) in listOf(TIcon.Gallery to Color(0xFFF07F62), TIcon.Music to Color(0xFF6C74E0), TIcon.Notes to Color(0xFF5FB58C)))
                        Box(Modifier.size(76.dp).clip(RoundedCornerShape(20.dp))) { TandemIconTile(icon, c) }
                }
            }
        }
        // The light's way through one song.
        for (p in listOf(0f, .25f, .5f, .75f, 1f)) shoot("way-${(p * 100).toInt()}") { WindowRoom(CoverLight.of(fakes[2].cover), wide, { p }, Modifier.fillMaxSize()) }
    }
}
